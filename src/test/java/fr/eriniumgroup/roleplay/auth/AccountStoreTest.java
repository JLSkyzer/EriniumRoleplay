package fr.eriniumgroup.roleplay.auth;

import fr.eriniumgroup.roleplay.auth.data.Account;
import fr.eriniumgroup.roleplay.auth.data.Account.Remembered;
import fr.eriniumgroup.roleplay.auth.data.AccountStore;
import fr.eriniumgroup.roleplay.auth.data.PasswordHasher.Hash;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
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
        for (int version : new int[] {0, 3, 99}) {
            Files.writeString(file(), "{\"format-version\":" + version + ",\"accounts\":[]}", StandardCharsets.UTF_8);
            assertTrue(AccountStore.load(file(), DIRECT).blocked(), "version " + version);
        }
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

    // ------------------------------------------------------------------------- version 2 : l'adresse retenue

    /** Un fichier tel que la version 1 du mod l'écrivait. */
    private static final String VERSION_1 = """
            {
              "format-version": 1,
              "accounts": [
                {
                  "name": "Alice",
                  "salt": "AwMDAwMDAwMDAwMDAwMDAw==",
                  "hash": "BAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQ=",
                  "iterations": 1000,
                  "createdAt": 42,
                  "mustChange": false
                },
                {
                  "name": "Bob_2",
                  "salt": "BwcHBwcHBwcHBwcHBwcHBw==",
                  "hash": "CAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAg=",
                  "iterations": 600000,
                  "createdAt": 43,
                  "mustChange": true
                }
              ]
            }
            """;

    private void writeVersion1() throws IOException {
        Files.createDirectories(file().getParent());
        Files.writeString(file(), VERSION_1, StandardCharsets.UTF_8);
    }

    private Path backup() {
        return file().resolveSibling("accounts.v1.json");
    }

    private AccountStore storeWith(String name, Remembered remembered) throws Exception {
        AccountStore store = AccountStore.load(file(), DIRECT);
        assertTrue(store.reserve(name));
        assertTrue(done(store.commit(new Account(name, cheapHash(1), 1L, false, remembered))));
        return store;
    }

    @Test
    void theFileIsWrittenInVersion2WithTheRememberedAddress() throws Exception {
        storeWith("Alice", new Remembered("203.0.113.7", 1_234L));

        assertTrue(Files.readString(file(), StandardCharsets.UTF_8).contains("\"format-version\": 2"));
        Account alice = AccountStore.load(file(), DIRECT).find("alice").orElseThrow();
        assertEquals("203.0.113.7", alice.remembered().address());
        assertEquals(1_234L, alice.remembered().at());
    }

    @Test
    void version1IsReadWithoutLosingAnAccountAndWithoutTouchingTheFile() throws Exception {
        writeVersion1();
        byte[] before = Files.readAllBytes(file());

        AccountStore store = AccountStore.load(file(), DIRECT);

        assertFalse(store.blocked());
        assertEquals(2, store.count());
        Account alice = store.find("alice").orElseThrow();
        assertEquals("Alice", alice.name());
        assertEquals(42L, alice.createdAt());
        assertEquals(1_000, alice.hash().iterations());
        assertArrayEquals(cheapHash(3).hash(), alice.hash().hash());
        assertEquals(null, alice.remembered(), "la version 1 ne retenait aucune adresse");
        assertTrue(store.find("bob_2").orElseThrow().mustChange());
        assertArrayEquals(before, Files.readAllBytes(file()), "lire ne réécrit pas");
    }

    @Test
    void theFirstWriteOverVersion1KeepsACopyOfIt() throws Exception {
        writeVersion1();
        byte[] before = Files.readAllBytes(file());
        AccountStore store = AccountStore.load(file(), DIRECT);

        assertTrue(store.reserve("Carol"));
        assertTrue(done(store.commit(account("Carol", 5))));

        assertArrayEquals(before, Files.readAllBytes(backup()), "la copie de la version 1 est intacte");
        AccountStore reloaded = AccountStore.load(file(), DIRECT);
        assertEquals(3, reloaded.count(), "aucun compte perdu");
        assertEquals(42L, reloaded.find("alice").orElseThrow().createdAt());
        assertTrue(reloaded.find("bob_2").orElseThrow().mustChange());

        // Une écriture suivante ne remplace pas la copie par la version 2.
        assertTrue(store.reserve("Dan"));
        assertTrue(done(store.commit(account("Dan", 6))));
        assertArrayEquals(before, Files.readAllBytes(backup()));
    }

    @Test
    void halfARememberedAddressBlocksTheStore() throws Exception {
        for (String extra : new String[] {"\"rememberedAddress\": \"203.0.113.7\",", "\"rememberedAt\": 12,",
                "\"rememberedAddress\": \"203.0.113.7\", \"rememberedAt\": \"hier\","}) {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), VERSION_1.replace("\"format-version\": 1", "\"format-version\": 2")
                    .replace("\"name\": \"Alice\",", "\"name\": \"Alice\", " + extra),
                    StandardCharsets.UTF_8);
            assertTrue(AccountStore.load(file(), DIRECT).blocked(), extra);
        }
    }

    @Test
    void forgettingAnAddressIsImmediateAndWritten() throws Exception {
        AccountStore store = storeWith("Alice", new Remembered("203.0.113.7", 1L));

        assertTrue(done(store.forgetRemembered("alice")));

        assertEquals(null, store.find("alice").orElseThrow().remembered());
        assertEquals(null, AccountStore.load(file(), DIRECT).find("alice").orElseThrow().remembered());
        assertTrue(done(store.forgetRemembered("alice")), "rien à oublier : ce n'est pas un échec");
        assertTrue(done(store.forgetRemembered("inconnu")));
    }

    @Test
    void anAddressIsForgottenInMemoryEvenWhenTheDiskFails() throws Exception {
        storeWith("Alice", new Remembered("203.0.113.7", 1L));
        AccountStore failing = AccountStore.load(file(), DIRECT, (target, data) -> {
            throw new IOException("disque plein");
        });

        assertFalse(done(failing.forgetRemembered("alice")), "l'échec se dit");
        assertEquals(null, failing.find("alice").orElseThrow().remembered(), "mais l'oubli vaut tout de suite");
    }

    @Test
    void aWriteInFlightNeverBringsAForgottenAddressBack() throws Exception {
        Deque<Runnable> writer = new ArrayDeque<>();
        AccountStore[] ref = new AccountStore[1];
        boolean[] interfere = new boolean[1];
        ref[0] = AccountStore.load(file(), writer::add, (target, data) -> {
            if (interfere[0]) {
                interfere[0] = false;
                ref[0].forgetRemembered("alice"); // le staff, pendant que l'écriture précédente touche le disque
            }
            Files.createDirectories(target.getParent());
            Files.write(target, data);
        });
        AccountStore store = ref[0];
        assertTrue(store.reserve("Alice"));
        store.commit(account("Alice", 1));
        writer.poll().run();

        interfere[0] = true;
        store.update("alice", current -> current.withRemembered(new Remembered("203.0.113.7", 1L)));
        while (!writer.isEmpty()) {
            writer.poll().run();
        }

        assertEquals(null, store.find("alice").orElseThrow().remembered());
        assertEquals(null, AccountStore.load(file(), DIRECT).find("alice").orElseThrow().remembered());
    }

    @Test
    void aForgetThatFailedAfterAWriteInFlightIsWrittenAtTheNextTry() throws Exception {
        Deque<Runnable> writer = new ArrayDeque<>();
        AccountStore[] ref = new AccountStore[1];
        boolean[] interfere = new boolean[1];
        boolean[] broken = new boolean[1];
        ref[0] = AccountStore.load(file(), writer::add, (target, data) -> {
            if (broken[0]) {
                throw new IOException("panne simulée");
            }
            if (interfere[0]) {
                interfere[0] = false;
                ref[0].forgetRemembered("alice");
            }
            Files.createDirectories(target.getParent());
            Files.write(target, data);
        });
        AccountStore store = ref[0];
        assertTrue(store.reserve("Alice"));
        store.commit(account("Alice", 1));
        writer.poll().run();

        interfere[0] = true;
        store.update("alice", current -> current.withRemembered(new Remembered("203.0.113.7", 1L)));
        writer.poll().run(); // l'écriture périmée touche le disque, l'adresse avec elle
        broken[0] = true;
        writer.poll().run(); // l'écriture de l'oubli échoue
        broken[0] = false;
        store.forgetRemembered("alice");
        while (!writer.isEmpty()) {
            writer.poll().run();
        }

        assertEquals(null, AccountStore.load(file(), DIRECT).find("alice").orElseThrow().remembered(),
                "l'adresse oubliée reste sur le disque");
    }

    @Test
    void aChangeThatNoLongerAppliesWritesNothing() throws Exception {
        AccountStore store = storeWith("Alice", null);
        byte[] before = Files.readAllBytes(file());
        assertFalse(done(store.update("alice", current -> null)));
        assertFalse(done(store.update("inconnu", current -> current)));
        assertArrayEquals(before, Files.readAllBytes(file()));
    }

    @Test
    void rememberingAnAddressDoesNotCancelAPasswordChange() throws Exception {
        AccountStore store = storeWith("Alice", null);
        Account read = store.find("alice").orElseThrow();
        assertTrue(done(store.update("alice", current -> current.withRemembered(new Remembered("203.0.113.7", 1L)))));

        assertTrue(done(store.replaceIfCurrent(read, new Account("Alice", cheapHash(9), 1L, false))),
                "le mot de passe n'a pas changé entre-temps : le changement s'applique");
        assertFalse(done(store.replaceIfCurrent(read, new Account("Alice", cheapHash(8), 1L, false))),
                "le mot de passe a changé : la demande est périmée");
    }

    @Test
    void theAccountsSharingAnAddressAreCounted() throws Exception {
        AccountStore store = storeWith("Alice", new Remembered("203.0.113.7", 1L));
        assertEquals(1, store.countRememberedAt("203.0.113.7"));
        assertTrue(store.reserve("Bruno"));
        assertTrue(done(store.commit(new Account("Bruno", cheapHash(2), 2L, false,
                new Remembered("203.0.113.7", 2L)))));
        assertEquals(2, store.countRememberedAt("203.0.113.7"));
        assertEquals(0, store.countRememberedAt("203.0.113.8"));
    }

    @Test
    void anAccountNeverPrintsItsAddress() {
        Account account = new Account("Alice", cheapHash(1), 1L, false, new Remembered("203.0.113.7", 1L));
        assertFalse(account.toString().contains("203.0.113.7"), account.toString());
    }
}
