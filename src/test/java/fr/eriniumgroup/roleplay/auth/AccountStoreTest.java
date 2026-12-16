package fr.eriniumgroup.roleplay.auth;

import fr.eriniumgroup.roleplay.auth.data.Account;
import fr.eriniumgroup.roleplay.auth.data.AccountStore;
import fr.eriniumgroup.roleplay.auth.data.PasswordHasher.Hash;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AccountStoreTest {

    private static final Executor DIRECT = Runnable::run;

    @TempDir
    Path dir;

    private Path file() {
        return dir.resolve("auth").resolve("accounts.json");
    }

    private static Hash cheapHash(int seed) {
        byte[] salt = new byte[16];
        byte[] hash = new byte[32];
        java.util.Arrays.fill(salt, (byte) seed);
        java.util.Arrays.fill(hash, (byte) (seed + 1));
        return new Hash(1_000, salt, hash);
    }

    private static Account account(String name, int seed) {
        return new Account(name, cheapHash(seed), 1_700_000_000_000L + seed, false);
    }

    private static boolean done(CompletableFuture<Boolean> future) throws Exception {
        return future.get(5, TimeUnit.SECONDS);
    }

    @Test
    void roundTripKeepsAccountsAndVersion() throws Exception {
        AccountStore store = AccountStore.load(file(), DIRECT);
        assertTrue(store.reserve("Alice"));
        assertTrue(done(store.commit(new Account("Alice", cheapHash(3), 42L, true))));
        assertTrue(store.reserve("Bob_2"));
        assertTrue(done(store.commit(account("Bob_2", 7))));

        String json = Files.readString(file(), StandardCharsets.UTF_8);
        assertTrue(json.contains("\"format-version\""));

        AccountStore reloaded = AccountStore.load(file(), DIRECT);
        assertFalse(reloaded.blocked());
        assertEquals(2, reloaded.count());
        Account alice = reloaded.find("alice").orElseThrow();
        assertEquals("Alice", alice.name());
        assertEquals(42L, alice.createdAt());
        assertTrue(alice.mustChange());
        assertEquals(1_000, alice.hash().iterations());
        assertArrayEquals(cheapHash(3).salt(), alice.hash().salt());
        assertArrayEquals(cheapHash(3).hash(), alice.hash().hash());
        assertFalse(reloaded.find("bob_2").orElseThrow().mustChange());
    }

    @Test
    void missingFileIsAnEmptyStoreNotABlockedOne() {
        AccountStore store = AccountStore.load(file(), DIRECT);
        assertFalse(store.blocked());
        assertEquals(0, store.count());
        assertTrue(store.find("alice").isEmpty());
    }

    @Test
    void reserveIsAtomicUnderConcurrency() throws Exception {
        AccountStore store = AccountStore.load(file(), DIRECT);
        int threads = 32;
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger wins = new AtomicInteger();
        Thread[] pool = new Thread[threads];
        for (int i = 0; i < threads; i++) {
            pool[i] = new Thread(() -> {
                try {
                    start.await();
                } catch (InterruptedException e) {
                    return;
                }
                if (store.reserve("Alice")) {
                    wins.incrementAndGet();
                }
            });
            pool[i].start();
        }
        start.countDown();
        for (Thread thread : pool) {
            thread.join(5_000);
        }
        assertEquals(1, wins.get());
    }

    @Test
    void reserveRefusesCaseAndLookalikeCollisions() throws Exception {
        AccountStore store = AccountStore.load(file(), DIRECT);
        assertTrue(store.reserve("Bob"));
        assertFalse(store.reserve("bob"), "meme pseudo, casse differente");
        assertFalse(store.reserve("B0b"), "0 pour o");
        assertTrue(done(store.commit(account("Bob", 1))));
        assertFalse(store.reserve("BOB"), "apres l'enregistrement aussi");
        assertFalse(store.reserve("B0B"));
        assertTrue(store.reserve("Rob"));

        AccountStore reloaded = AccountStore.load(file(), DIRECT);
        assertFalse(reloaded.reserve("b0b"), "les comptes relus gardent leur squelette");
    }

    @Test
    void commitFailureReleasesReservation() throws Exception {
        AccountStore store = AccountStore.load(file(), DIRECT, (target, data) -> {
            throw new IOException("disque plein");
        });
        assertTrue(store.reserve("Alice"));
        assertFalse(done(store.commit(account("Alice", 1))));
        assertEquals(0, store.count());
        assertTrue(store.find("alice").isEmpty());
        assertTrue(store.reserve("Alice"), "la reservation est annulee, le pseudo reste libre");
    }

    @Test
    void commitWithoutReservationIsRefused() throws Exception {
        AccountStore store = AccountStore.load(file(), DIRECT);
        assertFalse(done(store.commit(account("Alice", 1))));
        assertFalse(Files.exists(file()));
    }

    @Test
    void releaseFreesAReservedName() {
        AccountStore store = AccountStore.load(file(), DIRECT);
        assertTrue(store.reserve("Alice"));
        store.release("Alice");
        assertTrue(store.reserve("Alice"));
    }

    @Test
    void unreadableFileBlocksTheStore() throws Exception {
        Files.createDirectories(file().getParent());
        byte[] broken = "{\"format-version\":1,\"accounts\":[{\"name\":\"Al".getBytes(StandardCharsets.UTF_8);
        Files.write(file(), broken);

        AccountStore store = AccountStore.load(file(), DIRECT);

        assertTrue(store.blocked());
        assertTrue(store.find("alice").isEmpty());
        assertFalse(store.reserve("Alice"));
        assertFalse(done(store.commit(account("Alice", 1))));
        assertFalse(done(store.replace(account("Alice", 1))));
        assertArrayEquals(broken, Files.readAllBytes(file()), "le fichier n'est jamais touche");
    }

    @Test
    void emptyFileBlocksTheStore() throws Exception {
        Files.createDirectories(file().getParent());
        Files.write(file(), new byte[0]);
        assertTrue(AccountStore.load(file(), DIRECT).blocked());
    }

    @Test
    void unknownFormatVersionBlocks() throws Exception {
        Files.createDirectories(file().getParent());
        Files.writeString(file(), "{\"format-version\":2,\"accounts\":[]}", StandardCharsets.UTF_8);
        assertTrue(AccountStore.load(file(), DIRECT).blocked());
    }

    @Test
    void missingFieldBlocks() throws Exception {
        Files.createDirectories(file().getParent());
        Files.writeString(file(), "{\"format-version\":1,\"accounts\":[{\"name\":\"Alice\"}]}", StandardCharsets.UTF_8);
        assertTrue(AccountStore.load(file(), DIRECT).blocked());
    }

    @Test
    void duplicateKeysInFileBlock() throws Exception {
        AccountStore store = AccountStore.load(file(), DIRECT);
        assertTrue(store.reserve("Alice"));
        assertTrue(done(store.commit(account("Alice", 1))));
        String json = Files.readString(file(), StandardCharsets.UTF_8);
        String entry = json.substring(json.indexOf('[') + 1, json.lastIndexOf(']'));
        Files.writeString(file(), json.replace(entry, entry + "," + entry.replace("Alice", "ALICE")), StandardCharsets.UTF_8);
        assertTrue(AccountStore.load(file(), DIRECT).blocked());
    }

    @Test
    void writeLeavesNoTemporaryFileAndCreatesTheFolder() throws Exception {
        AccountStore store = AccountStore.load(file(), DIRECT);
        assertTrue(store.reserve("Alice"));
        assertTrue(done(store.commit(account("Alice", 1))));
        try (Stream<Path> files = Files.list(file().getParent())) {
            assertEquals(1, files.count(), "seul accounts.json reste");
        }
        assertTrue(Files.exists(file()));
    }

    @Test
    void failedWriteKeepsThePreviousFileIntact() throws Exception {
        AccountStore first = AccountStore.load(file(), DIRECT);
        assertTrue(first.reserve("Alice"));
        assertTrue(done(first.commit(account("Alice", 1))));
        byte[] before = Files.readAllBytes(file());

        AccountStore failing = AccountStore.load(file(), DIRECT, (target, data) -> {
            throw new IOException("coupure");
        });
        assertTrue(failing.reserve("Bob"));
        assertFalse(done(failing.commit(account("Bob", 2))));

        assertArrayEquals(before, Files.readAllBytes(file()));
        assertEquals(1, AccountStore.load(file(), DIRECT).count());
    }

    @Test
    void replaceChangesAnExistingAccountOnly() throws Exception {
        AccountStore store = AccountStore.load(file(), DIRECT);
        assertTrue(store.reserve("Alice"));
        assertTrue(done(store.commit(account("Alice", 1))));

        assertTrue(done(store.replace(new Account("Alice", cheapHash(9), 5L, true))));
        assertEquals(cheapHash(9).salt()[0], store.find("alice").orElseThrow().hash().salt()[0]);
        assertTrue(store.find("alice").orElseThrow().mustChange());
        assertFalse(done(store.replace(account("Zoe", 2))), "un compte inconnu ne se remplace pas");

        AccountStore reloaded = AccountStore.load(file(), DIRECT);
        assertTrue(reloaded.find("alice").orElseThrow().mustChange());
    }

    @Test
    void failedReplaceKeepsTheOldAccountInMemory() throws Exception {
        AccountStore store = AccountStore.load(file(), DIRECT, (target, data) -> {
            if (Files.exists(target)) {
                throw new IOException("coupure");
            }
            Files.createDirectories(target.getParent());
            Files.write(target, data);
        });
        assertTrue(store.reserve("Alice"));
        assertTrue(done(store.commit(account("Alice", 1))));
        assertFalse(done(store.replace(new Account("Alice", cheapHash(9), 5L, true))));
        assertFalse(store.find("alice").orElseThrow().mustChange());
        assertEquals(cheapHash(1).salt()[0], store.find("alice").orElseThrow().hash().salt()[0]);
    }

    @Test
    void findUsesLowerCaseKey() throws Exception {
        AccountStore store = AccountStore.load(file(), DIRECT);
        assertTrue(store.reserve("Alice"));
        assertTrue(done(store.commit(account("Alice", 1))));
        assertEquals("Alice", store.find("alice").orElseThrow().name());
        assertTrue(store.find("Alice").isEmpty(), "la cle est en minuscules : l'appelant la calcule");
    }

    @Test
    void writesAreSerializedOnTheGivenExecutor() throws Exception {
        AtomicInteger runs = new AtomicInteger();
        Executor counting = task -> {
            runs.incrementAndGet();
            task.run();
        };
        AccountStore store = AccountStore.load(file(), counting);
        assertTrue(store.reserve("Alice"));
        assertTrue(done(store.commit(account("Alice", 1))));
        assertEquals(1, runs.get());
    }
}
