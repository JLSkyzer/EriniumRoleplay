package fr.eriniumgroup.roleplay.auth;

import fr.eriniumgroup.roleplay.auth.data.Account;
import fr.eriniumgroup.roleplay.auth.data.AccountStore;
import fr.eriniumgroup.roleplay.auth.data.PasswordHasher;
import fr.eriniumgroup.roleplay.auth.logic.AttemptPolicy;
import fr.eriniumgroup.roleplay.auth.logic.AttemptPolicy.Settings;
import fr.eriniumgroup.roleplay.auth.logic.RememberRules;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthServiceTest {

    /** Garde les tâches jusqu'à {@link #runAll()} : on choisit l'instant où le calcul ou le fil serveur « tourne ». */
    private static final class Manual implements Executor {
        final Deque<Runnable> queue = new ArrayDeque<>();

        @Override
        public void execute(Runnable task) {
            queue.add(task);
        }

        void runAll() {
            while (!queue.isEmpty()) {
                queue.poll().run();
            }
        }
    }

    private static final String STRONG = "Zq7!kxP2-ok";
    private static final String OTHER = "Mv3#tRw9+fine";

    @TempDir
    Path dir;

    private Manual server;
    private Manual pool;
    private AccountStore store;
    private AttemptPolicy policy;
    private AuthService service;
    private AtomicLong now;
    private List<Long> delays;
    private Set<String> reserved;
    private RememberRules.Settings remember;
    private Predicate<InetAddress> ownAddress;

    @BeforeEach
    void setUp() {
        server = new Manual();
        pool = new Manual();
        now = new AtomicLong(1_700_000_000_000L);
        delays = new ArrayList<>();
        reserved = Set.of("killian");
        remember = new RememberRules.Settings(24 * HOUR, 1, false);
        ownAddress = address -> false;
        store = AccountStore.load(dir.resolve("accounts.json"), Runnable::run);
        policy = new AttemptPolicy(now::get, Settings.defaults());
        service = newService(pool);
    }

    private AuthService newService(Executor hashPool) {
        return new AuthService(store, policy, hashPool, server, () -> reserved, now::get, (delay, task) -> {
            delays.add(delay);
            task.run();
        }, () -> remember, address -> ownAddress.test(address));
    }

    private AuthSession session(String name) {
        return new AuthSession(UUID.randomUUID(), name, "1.1.1.1");
    }

    private static char[] pw(String s) {
        return s.toCharArray();
    }

    /** Un compte déjà inscrit, avec une empreinte bon marché (les essais de connexion restent rapides). */
    private void existing(String name, String password, boolean mustChange) throws Exception {
        assertTrue(store.reserve(name));
        assertTrue(store.commit(new Account(name, PasswordHasher.hash(pw(password), 1_000), now.get(), mustChange))
                .get());
    }

    private AuthResult[] capture() {
        return new AuthResult[1];
    }

    private void drain() {
        pool.runAll();
        server.runAll();
    }

    private AuthResult login(AuthSession s, String password) {
        AuthResult[] out = capture();
        service.login(s, pw(password), r -> out[0] = r);
        drain();
        return out[0];
    }

    private AuthResult register(AuthSession s, String password, String confirm) {
        AuthResult[] out = capture();
        service.register(s, pw(password), pw(confirm), r -> out[0] = r);
        drain();
        return out[0];
    }

    @Test
    void registerThenLoginSucceeds() {
        AuthSession first = session("Alice");
        assertEquals(AuthResult.OK, register(first, STRONG, STRONG));
        assertTrue(first.authenticated());
        assertEquals(1, store.count());

        AuthSession later = session("Alice");
        assertEquals(AuthResult.OK, login(later, STRONG));
        assertTrue(later.authenticated());
    }

    @Test
    void registeredAccountKeepsHashParameters() {
        register(session("Alice"), STRONG, STRONG);
        Account account = store.find("alice").orElseThrow();
        assertEquals(PasswordHasher.ITERATIONS, account.hash().iterations());
        assertFalse(account.mustChange());
        assertEquals(now.get(), account.createdAt());
    }

    @Test
    void loginWithoutAccountAsksToRegister() {
        AuthSession s = session("Alice");
        assertEquals(AuthResult.NEED_REGISTER, login(s, STRONG));
        assertFalse(s.authenticated());
    }

    @Test
    void loginWrongPasswordCountsFailureAndKeepsFrozen() throws Exception {
        existing("Alice", STRONG, false);
        AuthSession s = session("Alice");
        assertEquals(AuthResult.BAD_CREDENTIALS, login(s, OTHER));
        assertFalse(s.authenticated());
        assertFalse(s.inFlight(), "la session peut reessayer");
        assertEquals(AuthResult.OK, login(s, STRONG));
        assertTrue(s.authenticated());
    }

    @Test
    void fiveFailuresLockPair() throws Exception {
        existing("Alice", STRONG, false);
        AuthSession s = session("Alice");
        for (int i = 0; i < 4; i++) {
            assertEquals(AuthResult.BAD_CREDENTIALS, login(s, OTHER));
        }
        assertEquals(AuthResult.LOCKED, login(s, OTHER), "le cinquieme echec verrouille");
        assertEquals(AuthResult.LOCKED, login(s, STRONG), "meme avec le bon mot de passe");
        assertFalse(s.authenticated());
        AuthSession otherAddress = new AuthSession(UUID.randomUUID(), "Alice", "9.9.9.9");
        assertEquals(AuthResult.OK, login(otherAddress, STRONG), "le proprietaire depuis son adresse n'est pas verrouille");
    }

    @Test
    void failuresAreCountedEvenWhenTheSessionClosedMeanwhile() throws Exception {
        existing("Alice", STRONG, false);
        for (int i = 0; i < 5; i++) {
            AuthSession s = session("Alice");
            service.login(s, pw(OTHER), r -> {
            });
            s.markClosed();
            drain();
        }
        assertFalse(policy.canTry("alice", "1.1.1.1").allowed(), "se deconnecter ne cache pas les echecs");
    }

    @Test
    void slowdownIsAppliedThroughTheScheduler() throws Exception {
        existing("Alice", STRONG, false);
        for (int i = 0; i < 10; i++) {
            policy.failure("alice", "10.0.0." + i);
        }
        assertEquals(AuthResult.OK, login(session("Alice"), STRONG));
        assertEquals(List.of(1_000L), delays);
    }

    @Test
    void registerRefusedWhenReserved() {
        AuthSession s = session("Killian");
        assertEquals(AuthResult.NAME_RESERVED, register(s, STRONG, STRONG));
        assertFalse(s.authenticated());
        assertEquals(0, store.count());
    }

    @Test
    void registerRefusedWhenNameTakenOrLookalike() throws Exception {
        existing("Bob", STRONG, false);
        assertEquals(AuthResult.NAME_RESERVED, register(session("Bob"), OTHER, OTHER));
        assertEquals(AuthResult.NAME_RESERVED, register(session("B0b"), OTHER, OTHER));
        assertEquals(1, store.count());
    }

    @Test
    void registerRefusedWhenStoreBlocked() throws Exception {
        Path broken = dir.resolve("broken.json");
        Files.writeString(broken, "{ pas du json", StandardCharsets.UTF_8);
        store = AccountStore.load(broken, Runnable::run);
        service = newService(pool);
        assertEquals(AuthResult.BLOCKED, register(session("Alice"), STRONG, STRONG));
        assertEquals(AuthResult.BLOCKED, login(session("Alice"), STRONG));
        assertEquals("{ pas du json", Files.readString(broken, StandardCharsets.UTF_8));
    }

    @Test
    void nameMismatchByCaseRefused() throws Exception {
        existing("Alice", STRONG, false);
        AuthSession s = session("alice");
        assertEquals(AuthResult.NAME_MISMATCH, login(s, STRONG));
        assertFalse(s.authenticated());
    }

    @Test
    void invalidNameRefused() {
        assertEquals(AuthResult.NAME_INVALID, register(session("Bo b"), STRONG, STRONG));
        assertEquals(AuthResult.NAME_INVALID, login(session("Bo b"), STRONG));
    }

    @Test
    void confirmationMustMatch() {
        assertEquals(AuthResult.MISMATCH, register(session("Alice"), STRONG, OTHER));
        assertEquals(0, store.count());
    }

    @Test
    void weakPasswordRefusedBeforeHashing() {
        AtomicInteger queued = new AtomicInteger();
        service = newService(task -> queued.incrementAndGet());
        AuthResult[] out = capture();
        service.register(session("Alice"), pw("password"), pw("password"), r -> out[0] = r);
        server.runAll();
        assertEquals(AuthResult.WEAK_PASSWORD, out[0]);
        assertEquals(0, queued.get(), "aucun calcul mis en file");
        assertTrue(store.reserve("Alice"), "le pseudo n'est pas reste reserve");
    }

    @Test
    void registrationLimitPerAddress() {
        for (int i = 0; i < 3; i++) {
            assertEquals(AuthResult.OK, register(session("Player" + i), STRONG, STRONG));
        }
        assertEquals(AuthResult.REGISTRATION_LIMIT, register(session("Player9"), STRONG, STRONG));
        assertEquals(3, store.count());
    }

    @Test
    void queueFullAnswersBusyImmediately() {
        service = newService(task -> {
            throw new RejectedExecutionException("file pleine");
        });
        AuthSession s = session("Alice");
        AuthResult[] out = capture();
        service.register(s, pw(STRONG), pw(STRONG), r -> out[0] = r);
        server.runAll();
        assertEquals(AuthResult.BUSY, out[0]);
        assertFalse(s.inFlight());
        assertTrue(store.reserve("Alice"), "la reservation est annulee");
    }

    @Test
    void onlyOneRequestInFlightPerSession() throws Exception {
        existing("Alice", STRONG, false);
        AuthSession s = session("Alice");
        AuthResult[] first = capture();
        AuthResult[] second = capture();
        service.login(s, pw(STRONG), r -> first[0] = r);
        assertTrue(s.inFlight());
        service.login(s, pw(STRONG), r -> second[0] = r);
        server.runAll();
        assertEquals(AuthResult.BUSY, second[0]);
        assertEquals(null, first[0], "la premiere demande n'est pas terminee");
        assertTrue(s.inFlight(), "un refus BUSY ne libere pas la demande en cours");
        drain();
        assertEquals(AuthResult.OK, first[0]);
        assertFalse(s.inFlight());
    }

    @Test
    void lateResultAfterDisconnectIsIgnored() throws Exception {
        existing("Alice", STRONG, false);
        AuthSession s = session("Alice");
        AuthResult[] out = capture();
        service.login(s, pw(STRONG), r -> out[0] = r);
        s.markClosed();
        drain();
        assertEquals(null, out[0], "done n'est jamais appele");
        assertFalse(s.authenticated(), "le drapeau reste faux");
    }

    @Test
    void lateResultOfOldSessionDoesNotAuthenticateNewSessionOfSameName() throws Exception {
        existing("Alice", STRONG, false);
        AuthSession old = session("Alice");
        service.login(old, pw(STRONG), r -> {
        });
        old.markClosed();
        AuthSession fresh = session("Alice");
        drain();
        assertFalse(old.authenticated());
        assertFalse(fresh.authenticated(), "la nouvelle session doit faire sa propre connexion");
    }

    @Test
    void mustChangeAccountReturnsMustChangeUntilChanged() throws Exception {
        existing("Alice", STRONG, true);
        AuthSession s = session("Alice");
        assertEquals(AuthResult.MUST_CHANGE, login(s, STRONG));
        assertFalse(s.authenticated(), "toujours gelee tant que le mot de passe n'est pas change");
        assertTrue(s.mustChangePending());

        AuthResult[] out = capture();
        service.change(s, pw(STRONG), pw(OTHER), r -> out[0] = r);
        drain();
        assertEquals(AuthResult.OK, out[0]);
        assertTrue(s.authenticated());
        assertFalse(store.find("alice").orElseThrow().mustChange());

        assertEquals(AuthResult.OK, login(session("Alice"), OTHER));
        assertEquals(AuthResult.BAD_CREDENTIALS, login(session("Alice"), STRONG));
    }

    @Test
    void changeNeedsOldPassword() throws Exception {
        existing("Alice", STRONG, false);
        AuthSession s = session("Alice");
        assertEquals(AuthResult.OK, login(s, STRONG));
        AuthResult[] out = capture();
        service.change(s, pw(OTHER), pw("Xy5$uvwq8!"), r -> out[0] = r);
        drain();
        assertEquals(AuthResult.BAD_CREDENTIALS, out[0]);
        assertEquals(AuthResult.OK, login(session("Alice"), STRONG), "le mot de passe n'a pas change");
    }

    @Test
    void changeRefusedForAFrozenSession() throws Exception {
        existing("Alice", STRONG, false);
        AuthSession s = session("Alice");
        AuthResult[] out = capture();
        service.change(s, pw(STRONG), pw(OTHER), r -> out[0] = r);
        drain();
        assertEquals(AuthResult.BAD_CREDENTIALS, out[0], "une session non connectee ne change rien");
        assertEquals(AuthResult.OK, login(session("Alice"), STRONG));
    }

    @Test
    void changeRefusesWeakOrUnchangedPassword() throws Exception {
        existing("Alice", STRONG, false);
        AuthSession s = session("Alice");
        assertEquals(AuthResult.OK, login(s, STRONG));
        AuthResult[] out = capture();
        service.change(s, pw(STRONG), pw("password"), r -> out[0] = r);
        drain();
        assertEquals(AuthResult.WEAK_PASSWORD, out[0]);
        service.change(s, pw(STRONG), pw(STRONG), r -> out[0] = r);
        drain();
        assertEquals(AuthResult.WEAK_PASSWORD, out[0], "le nouveau doit etre different");
    }

    @Test
    void staffCreateMakesMustChangeAccountEvenForAReservedName() {
        AuthResult[] out = capture();
        service.createByStaff("Killian", pw("Tmp-pass-1234"), r -> out[0] = r);
        drain();
        assertEquals(AuthResult.OK, out[0]);
        Account account = store.find("killian").orElseThrow();
        assertEquals("Killian", account.name());
        assertTrue(account.mustChange());

        AuthSession s = session("Killian");
        assertEquals(AuthResult.MUST_CHANGE, login(s, "Tmp-pass-1234"));
    }

    @Test
    void staffCreateRefusesATakenName() throws Exception {
        existing("Alice", STRONG, false);
        AuthResult[] out = capture();
        service.createByStaff("alice", pw("Tmp-pass-1234"), r -> out[0] = r);
        drain();
        assertEquals(AuthResult.NAME_RESERVED, out[0]);
    }

    @Test
    void staffResetKeepsAccountAndSetsMustChange() throws Exception {
        existing("Alice", STRONG, false);
        long created = store.find("alice").orElseThrow().createdAt();
        for (int i = 0; i < 5; i++) {
            policy.failure("alice", "1.1.1.1");
        }
        AuthResult[] out = capture();
        service.resetByStaff("Alice", pw("Tmp-pass-1234"), r -> out[0] = r);
        drain();
        assertEquals(AuthResult.OK, out[0]);
        Account account = store.find("alice").orElseThrow();
        assertTrue(account.mustChange());
        assertEquals(created, account.createdAt());
        assertEquals(AuthResult.MUST_CHANGE, login(session("Alice"), "Tmp-pass-1234"), "le verrou a aussi ete leve");
        assertEquals(AuthResult.BAD_CREDENTIALS, login(session("Alice"), STRONG));
    }

    @Test
    void staffResetOfUnknownAccountIsRefused() {
        AuthResult[] out = capture();
        service.resetByStaff("Nobody", pw("Tmp-pass-1234"), r -> out[0] = r);
        drain();
        assertEquals(AuthResult.NEED_REGISTER, out[0]);
        assertEquals(0, store.count());
    }

    @Test
    void unlockLiftsTheLock() throws Exception {
        existing("Alice", STRONG, false);
        for (int i = 0; i < 5; i++) {
            policy.failure("alice", "1.1.1.1");
        }
        assertEquals(AuthResult.LOCKED, login(session("Alice"), STRONG));
        service.unlock("alice");
        assertEquals(AuthResult.OK, login(session("Alice"), STRONG));
    }

    @Test
    void passwordArraysAreZeroedAfterUse() throws Exception {
        existing("Alice", STRONG, false);
        char[] good = pw(STRONG);
        service.login(session("Alice"), good, r -> {
        });
        drain();
        assertTrue(allZero(good), "apres une connexion");

        char[] weak = pw("password");
        char[] weakConfirm = pw("password");
        service.register(session("Bob"), weak, weakConfirm, r -> {
        });
        drain();
        assertTrue(allZero(weak) && allZero(weakConfirm), "apres un refus immediat");

        char[] pass = pw(STRONG);
        char[] confirm = pw(STRONG);
        service.register(session("Carol"), pass, confirm, r -> {
        });
        drain();
        assertTrue(allZero(pass) && allZero(confirm), "apres une inscription");
    }

    private static boolean allZero(char[] chars) {
        for (char c : chars) {
            if (c != 0) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------- relecture finale : saturation et courses

    @Test
    void registrationQuotaIsTakenBeforeTheComputeRuns() {
        int allowed = Settings.defaults().registrationsPerAddressPerDay();
        for (int i = 0; i < allowed; i++) {
            service.register(session("Joueur" + i), pw(STRONG + i), pw(STRONG + i), r -> { });
        }
        // Aucun calcul n'a encore tourné : la demande suivante de la même adresse est déjà refusée.
        AuthResult[] last = capture();
        service.register(session("Autre"), pw(OTHER), pw(OTHER), r -> last[0] = r);
        drain();
        assertEquals(AuthResult.REGISTRATION_LIMIT, last[0]);
        assertEquals(allowed, store.count());
    }

    @Test
    void registerOfASessionClosedBeforeTheComputeIsAbandonedAndGivesItsQuotaBack() {
        int allowed = Settings.defaults().registrationsPerAddressPerDay();
        for (int i = 0; i < allowed; i++) {
            AuthSession gone = session("Parti" + i);
            service.register(gone, pw(STRONG + i), pw(STRONG + i), r -> { });
            gone.markClosed();
        }
        drain();
        assertEquals(0, store.count(), "un compte a été créé pour une session déjà fermée");
        assertTrue(store.find("parti0").isEmpty());
        assertEquals(AuthResult.OK, register(session("Parti0"), STRONG, STRONG), "pseudo et quota rendus");
    }

    @Test
    void aChangeInFlightLosesAgainstAStaffReset() throws Exception {
        existing("Alice", STRONG, false);
        AuthSession alice = session("Alice");
        alice.authenticate();
        AuthResult[] change = capture();
        AuthResult[] reset = capture();
        service.change(alice, pw(STRONG), pw(OTHER), r -> change[0] = r);
        service.resetByStaff("Alice", pw("Provisoire-42x"), r -> reset[0] = r);
        // La réinitialisation du staff passe avant l'écriture du changement qui était déjà en route.
        pool.queue.pollLast().run();
        drain();
        assertEquals(AuthResult.OK, reset[0]);
        assertEquals(AuthResult.BAD_CREDENTIALS, change[0], "le changement périmé ne doit pas l'emporter");
        Account stored = store.find("alice").orElseThrow();
        assertTrue(stored.mustChange());
        assertTrue(PasswordHasher.verify(pw("Provisoire-42x"), stored.hash()));
    }

    @Test
    void boundedPoolRefusesBeyondItsQueue() throws Exception {
        java.util.concurrent.ExecutorService bounded = AuthService.boundedPool(1, 2, Thread::new);
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        try {
            bounded.execute(() -> {
                started.countDown();
                try {
                    release.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            assertTrue(started.await(5, TimeUnit.SECONDS));
            bounded.execute(() -> { });
            bounded.execute(() -> { });
            assertThrows(RejectedExecutionException.class, () -> bounded.execute(() -> { }));
        } finally {
            release.countDown();
            bounded.shutdownNow();
        }
    }

    // ------------------------------------------------------------------------- reconnexion par adresse

    private static final long HOUR = 3_600_000L;
    private static final String HOME = "203.0.113.7";

    private static AuthSession from(String name, String address) {
        return new AuthSession(UUID.randomUUID(), name, address);
    }

    private boolean resume(String name, String address) {
        AuthSession s = from(name, address);
        boolean resumed = service.resume(s);
        assertEquals(resumed, s.authenticated(), "la session n'est libre que si la reconnexion a eu lieu");
        assertEquals(resumed, s.resumed());
        return resumed;
    }

    private void loggedInFrom(String name, String address) throws Exception {
        existing(name, STRONG, false);
        assertEquals(AuthResult.OK, login(from(name, address), STRONG));
    }

    @Test
    void aPasswordLoginOpensTheDoorToTheSameAddress() throws Exception {
        existing("Alice", STRONG, false);
        assertFalse(resume("Alice", HOME), "un compte sans adresse retenue demande son mot de passe");
        assertEquals(AuthResult.OK, login(from("Alice", HOME), STRONG));
        assertTrue(resume("Alice", HOME));
        assertFalse(resume("Alice", "203.0.113.8"), "une autre adresse redemande le mot de passe");
    }

    @Test
    void aRegistrationRemembersTheAddressToo() {
        assertEquals(AuthResult.OK, register(from("Alice", HOME), STRONG, STRONG));
        assertTrue(resume("Alice", HOME));
    }

    @Test
    void aWrongPasswordRemembersNothing() throws Exception {
        existing("Alice", STRONG, false);
        assertEquals(AuthResult.BAD_CREDENTIALS, login(from("Alice", HOME), OTHER));
        assertFalse(resume("Alice", HOME));
    }

    @Test
    void theDoorClosesAfterTheDurationAndReconnectingDoesNotExtendIt() throws Exception {
        loggedInFrom("Alice", HOME);
        now.addAndGet(23 * HOUR);
        assertTrue(resume("Alice", HOME));
        now.addAndGet(HOUR - 1);
        assertTrue(resume("Alice", HOME));
        now.addAndGet(1);
        assertFalse(resume("Alice", HOME), "24 h après le mot de passe, quelles que soient les reconnexions");
    }

    @Test
    void shorteningOrDisablingTheDurationAppliesAtOnce() throws Exception {
        loggedInFrom("Alice", HOME);
        now.addAndGet(2 * HOUR);
        remember = new RememberRules.Settings(HOUR, 1, false);
        assertFalse(resume("Alice", HOME));
        remember = new RememberRules.Settings(0, 1, false);
        assertFalse(resume("Alice", HOME));
    }

    @Test
    void aLoginWhileDisabledErasesTheOldAddress() throws Exception {
        loggedInFrom("Alice", HOME);
        remember = new RememberRules.Settings(0, 1, false);
        assertEquals(AuthResult.OK, login(from("Alice", HOME), STRONG));
        assertEquals(null, store.find("alice").orElseThrow().remembered(), "aucune adresse gardée quand c'est éteint");
    }

    @Test
    void loopbackIsNeverRememberedAndForgetsThePreviousAddress() throws Exception {
        loggedInFrom("Alice", HOME);
        assertEquals(AuthResult.OK, login(from("Alice", "127.0.0.1"), STRONG));
        assertEquals(null, store.find("alice").orElseThrow().remembered());
        assertFalse(resume("Alice", "127.0.0.1"));
        assertFalse(resume("Alice", HOME), "le dernier mot de passe saisi ne l'a pas été de là");
    }

    @Test
    void anAddressOfTheServerItselfNeverOpens() throws Exception {
        remember = new RememberRules.Settings(24 * HOUR, 1, true);
        loggedInFrom("Alice", "192.168.1.10");
        assertTrue(resume("Alice", "192.168.1.10"));
        ownAddress = address -> address.getHostAddress().equals("192.168.1.10");
        assertFalse(resume("Alice", "192.168.1.10"));
    }

    @Test
    void aTemporaryPasswordNeverOpensTheDoorAndErasesTheMemory() throws Exception {
        existing("Alice", STRONG, true);
        assertEquals(AuthResult.MUST_CHANGE, login(from("Alice", HOME), STRONG));
        assertFalse(resume("Alice", HOME));
        assertTrue(store.update("alice", a -> a.withRemembered(new Account.Remembered(HOME, now.get()))).get());
        assertFalse(resume("Alice", HOME), "même avec une adresse dans le fichier");
        assertEquals(AuthResult.MUST_CHANGE, login(from("Alice", HOME), STRONG));
        assertEquals(null, store.find("alice").orElseThrow().remembered());
    }

    @Test
    void aPasswordChangeKeepsOnlyTheAddressThatChangedIt() throws Exception {
        loggedInFrom("Alice", HOME);
        AuthSession elsewhere = from("Alice", "198.51.100.4");
        elsewhere.authenticate();
        AuthResult[] out = capture();
        service.change(elsewhere, pw(STRONG), pw(OTHER), r -> out[0] = r);
        drain();
        assertEquals(AuthResult.OK, out[0]);
        assertFalse(resume("Alice", HOME));
        assertTrue(resume("Alice", "198.51.100.4"));
    }

    @Test
    void theTemporaryPasswordChangeRemembersTheAddress() throws Exception {
        existing("Alice", STRONG, true);
        AuthSession s = from("Alice", HOME);
        assertEquals(AuthResult.MUST_CHANGE, login(s, STRONG));
        AuthResult[] out = capture();
        service.change(s, pw(STRONG), pw(OTHER), r -> out[0] = r);
        drain();
        assertEquals(AuthResult.OK, out[0]);
        assertTrue(resume("Alice", HOME));
    }

    @Test
    void aStaffResetClosesTheDoorBeforeTheNewPasswordIsEvenComputed() throws Exception {
        loggedInFrom("Alice", HOME);
        AuthResult[] out = capture();
        service.resetByStaff("Alice", pw("Tmp-pass-1234"), r -> out[0] = r);
        assertFalse(resume("Alice", HOME), "pendant le calcul du mot de passe provisoire");
        drain();
        assertEquals(AuthResult.OK, out[0]);
        assertFalse(resume("Alice", HOME));
    }

    @Test
    void anAccountCreatedByTheStaffRemembersNothing() {
        AuthResult[] out = capture();
        service.createByStaff("Alice", pw("Tmp-pass-1234"), r -> out[0] = r);
        drain();
        assertEquals(null, store.find("alice").orElseThrow().remembered());
    }

    @Test
    void anAddressSharedByTwoAccountsOpensNeitherOfThem() throws Exception {
        loggedInFrom("Alice", HOME);
        loggedInFrom("Bruno", HOME);
        assertFalse(resume("Alice", HOME), "Bruno, ou n'importe qui derrière le même proxy, ne devient pas Alice");
        assertFalse(resume("Bruno", HOME));
        remember = new RememberRules.Settings(24 * HOUR, 2, false);
        assertTrue(resume("Alice", HOME), "réglage relevé par l'administrateur (foyer)");
    }

    @Test
    void anotherCaseOfTheNameIsNotTheSameAccount() throws Exception {
        loggedInFrom("Alice", HOME);
        assertFalse(resume("alice", HOME));
        assertFalse(resume("Al ice", HOME));
    }

    @Test
    void aLockedPairMustTypeThePassword() throws Exception {
        loggedInFrom("Alice", HOME);
        for (int i = 0; i < 5; i++) {
            policy.failure("alice", HOME);
        }
        assertFalse(resume("Alice", HOME));
    }

    @Test
    void aClosedSessionIsNeverReconnected() throws Exception {
        loggedInFrom("Alice", HOME);
        AuthSession s = from("Alice", HOME);
        s.markClosed();
        assertFalse(service.resume(s));
        assertFalse(s.authenticated());
    }

    @Test
    void forgettingAsksForThePasswordAgain() throws Exception {
        loggedInFrom("Alice", HOME);
        AuthResult[] out = capture();
        service.forget("Alice", r -> out[0] = r);
        assertFalse(resume("Alice", HOME), "tout de suite");
        server.runAll();
        assertEquals(AuthResult.OK, out[0]);
        assertEquals(AuthResult.OK, login(from("Alice", HOME), STRONG));
        assertTrue(resume("Alice", HOME), "un nouveau mot de passe saisi la retient de nouveau");
    }

    @Test
    void aForgetThatCannotBeWrittenIsSaid() throws Exception {
        loggedInFrom("Alice", HOME);
        store = AccountStore.load(dir.resolve("accounts.json"), Runnable::run, (target, data) -> {
            throw new IOException("disque plein");
        });
        service = newService(pool);
        AuthResult[] out = capture();
        service.forget("Alice", r -> out[0] = r);
        server.runAll();
        assertEquals(AuthResult.BLOCKED, out[0]);
    }

    @Test
    void anUnreadableAccountFileOpensNoDoor() throws Exception {
        Path broken = dir.resolve("broken.json");
        Files.writeString(broken, "{ pas du json", StandardCharsets.UTF_8);
        store = AccountStore.load(broken, Runnable::run);
        service = newService(pool);
        assertFalse(resume("Alice", HOME));
    }
}
