package fr.eriniumgroup.roleplay.auth;

import fr.eriniumgroup.roleplay.auth.data.Account;
import fr.eriniumgroup.roleplay.auth.data.AccountStore;
import fr.eriniumgroup.roleplay.auth.data.PasswordHasher;
import fr.eriniumgroup.roleplay.auth.logic.AttemptPolicy;
import fr.eriniumgroup.roleplay.auth.logic.AttemptPolicy.Decision;
import fr.eriniumgroup.roleplay.auth.logic.AuthRules;
import fr.eriniumgroup.roleplay.auth.logic.RememberRules;
import fr.eriniumgroup.roleplay.core.Reference;

import java.net.InetAddress;
import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.LongSupplier;

/**
 * Inscrire, connecter, changer et réinitialiser un mot de passe. Le service ne connaît pas Minecraft : il reçoit une
 * {@link AuthSession}, un fil de calcul et le fil serveur.
 *
 * <ul>
 *   <li>Le hachage (centaines de ms) tourne sur {@code hashPool}, jamais sur le fil serveur. Pool saturé : réponse
 *   {@link AuthResult#BUSY} immédiate.</li>
 *   <li>Une seule demande à la fois par session ; une autre reçoit {@code BUSY} sans interrompre la première.</li>
 *   <li>{@code done} est toujours appelé sur le fil serveur, et <strong>seulement si la session est toujours
 *   ouverte</strong> ; c'est ce moment-là, et aucun autre, qui lève le gel. Les compteurs d'échecs, eux, comptent même si
 *   la session s'est fermée entre-temps : se déconnecter ne cache pas une tentative.</li>
 *   <li>Les tableaux de mot de passe reçus sont effacés par le service dans tous les cas.</li>
 *   <li>Chaque mot de passe réellement saisi (inscription, connexion, changement) remplace l'adresse retenue par celle de
 *   la session, ou l'efface si elle ne peut pas l'être ; un mot de passe provisoire et toute remise du staff
 *   l'effacent. {@link #resume} ne fait que la lire : une reconnexion ne la prolonge jamais.</li>
 * </ul>
 */
public final class AuthService {

    /** Retarde une tâche (ralentissement par pseudo) sans bloquer de fil : un vrai planificateur en production. */
    @FunctionalInterface
    public interface Scheduler {
        void schedule(long delayMillis, Runnable task);
    }

    private static final long WRITE_TIMEOUT_SECONDS = 15;

    /** Le pool de calcul : {@code threads} fils et une file de {@code queue} places ; au-delà, l'exécution est refusée. */
    public static java.util.concurrent.ExecutorService boundedPool(int threads, int queue,
                                                                    java.util.concurrent.ThreadFactory factory) {
        return new java.util.concurrent.ThreadPoolExecutor(threads, threads, 0L, TimeUnit.MILLISECONDS,
                new java.util.concurrent.ArrayBlockingQueue<>(queue), factory,
                new java.util.concurrent.ThreadPoolExecutor.AbortPolicy());
    }

    private final AccountStore store;
    private final AttemptPolicy policy;
    private final java.util.concurrent.Executor hashPool;
    private final java.util.concurrent.Executor serverThread;
    private final Supplier<Set<String>> reservedNames;
    private final LongSupplier now;
    private final Scheduler scheduler;
    private final Supplier<RememberRules.Settings> remember;
    private final Predicate<InetAddress> ownAddress;

    public AuthService(AccountStore store, AttemptPolicy policy, java.util.concurrent.Executor hashPool,
                       java.util.concurrent.Executor serverThread, Supplier<Set<String>> reservedNames,
                       LongSupplier now, Scheduler scheduler,
                       Supplier<RememberRules.Settings> remember, Predicate<InetAddress> ownAddress) {
        this.store = store;
        this.policy = policy;
        this.hashPool = hashPool;
        this.serverThread = serverThread;
        this.reservedNames = reservedNames;
        this.now = now;
        this.scheduler = scheduler;
        this.remember = remember;
        this.ownAddress = ownAddress;
    }

    // --------------------------------------------------------------------------------------- reconnexion par adresse

    /**
     * Libère la session sans mot de passe si elle arrive de l'adresse retenue pour ce compte, dans le délai. Sur le fil
     * serveur, sans calcul. Au moindre doute la réponse est non : compte à mot de passe provisoire, pseudo d'une autre
     * casse, adresse locale ou inconnue, adresse commune à trop de comptes, couple verrouillé, fichier illisible.
     */
    public boolean resume(AuthSession session) {
        if (session.closed() || session.authenticated() || store.blocked()) {
            return false;
        }
        RememberRules.Settings settings = remember.get();
        String name = session.name();
        if (settings.durationMillis() <= 0 || !AuthRules.validName(name)) {
            return false;
        }
        String key = AuthRules.key(name);
        Account account = store.find(key).orElse(null);
        if (account == null || !account.name().equals(name) || account.mustChange()) {
            return false;
        }
        Account.Remembered remembered = account.remembered();
        if (remembered == null
                || !RememberRules.stillValid(remembered.at(), now.getAsLong(), settings.durationMillis())) {
            return false;
        }
        boolean sameAddress = RememberRules
                .eligible(session.address(), ownAddress, settings.privateAddresses())
                .map(remembered.address()::equals).orElse(false);
        if (!sameAddress || store.countRememberedAt(remembered.address()) > settings.maxAccountsPerAddress()
                || !policy.canTry(key, session.address()).allowed()) {
            return false;
        }
        session.resume();
        return true;
    }

    /** {@code /deconnexion} : oublie l'adresse ; {@code done} sur le fil serveur, {@code BLOCKED} si le disque refuse. */
    public void forget(String name, Consumer<AuthResult> done) {
        store.forgetRemembered(AuthRules.key(name))
                .thenAccept(written -> serverThread.execute(() -> done.accept(written ? AuthResult.OK
                        : AuthResult.BLOCKED)));
    }

    /** Ce qu'un mot de passe saisi maintenant par cette session fait retenir, ou {@code null}. */
    private Account.Remembered entry(AuthSession session) {
        RememberRules.Settings settings = remember.get();
        if (settings.durationMillis() <= 0) {
            return null;
        }
        return RememberRules.eligible(session.address(), ownAddress, settings.privateAddresses())
                .map(address -> new Account.Remembered(address, now.getAsLong())).orElse(null);
    }

    /** Note l'adresse d'une connexion réussie. Une écriture ratée ne refuse pas la connexion, mais ne laisse rien. */
    private void rememberEntry(Account verified, AuthSession session) {
        String key = AuthRules.key(verified.name());
        Account.Remembered entry = entry(session);
        boolean written = entry != null && waitFor(store.update(key, current ->
                AccountStore.samePassword(current, verified) ? current.withRemembered(entry) : null));
        if (!written) {
            waitFor(store.forgetRemembered(key));
        }
    }

    // ------------------------------------------------------------------------------------------------ inscription

    public void register(AuthSession session, char[] password, char[] confirm, Consumer<AuthResult> done) {
        if (!begin(session, done, password, confirm)) {
            return;
        }
        String name = session.name();
        if (store.blocked()) {
            refuse(session, AuthResult.BLOCKED, done, password, confirm);
            return;
        }
        if (!AuthRules.validName(name)) {
            refuse(session, AuthResult.NAME_INVALID, done, password, confirm);
            return;
        }
        if (reservedNames.get().contains(AuthRules.key(name))) {
            refuse(session, AuthResult.NAME_RESERVED, done, password, confirm);
            return;
        }
        if (!Arrays.equals(password, confirm)) {
            refuse(session, AuthResult.MISMATCH, done, password, confirm);
            return;
        }
        if (AuthRules.check(password, name).isPresent()) {
            refuse(session, AuthResult.WEAK_PASSWORD, done, password, confirm);
            return;
        }
        String address = session.address();
        if (!policy.takeRegistration(address, store.count())) {
            refuse(session, AuthResult.REGISTRATION_LIMIT, done, password, confirm);
            return;
        }
        if (!store.reserve(name)) {
            policy.refundRegistration(address);
            refuse(session, AuthResult.NAME_RESERVED, done, password, confirm);
            return;
        }
        Runnable giveBack = () -> {
            store.release(name);
            policy.refundRegistration(address);
        };
        compute(session, done, () -> {
            if (session.closed()) {
                // Partie pendant l'attente dans la file : on ne calcule pas, on ne crée pas de compte, on rend tout.
                giveBack.run();
                return AuthResult.BUSY;
            }
            Account account = new Account(name, PasswordHasher.hash(password), now.getAsLong(), false, entry(session));
            if (!writeNew(account)) {
                policy.refundRegistration(address);
                return AuthResult.BLOCKED;
            }
            return AuthResult.OK;
        }, giveBack, password, confirm);
    }

    // ------------------------------------------------------------------------------------------------ connexion

    public void login(AuthSession session, char[] password, Consumer<AuthResult> done) {
        if (!begin(session, done, password)) {
            return;
        }
        String name = session.name();
        if (store.blocked()) {
            refuse(session, AuthResult.BLOCKED, done, password);
            return;
        }
        if (!AuthRules.validName(name)) {
            refuse(session, AuthResult.NAME_INVALID, done, password);
            return;
        }
        String key = AuthRules.key(name);
        Optional<Account> found = store.find(key);
        if (found.isEmpty()) {
            refuse(session, AuthResult.NEED_REGISTER, done, password);
            return;
        }
        Account account = found.get();
        if (!account.name().equals(name)) {
            refuse(session, AuthResult.NAME_MISMATCH, done, password);
            return;
        }
        Decision decision = policy.canTry(key, session.address());
        if (!decision.allowed()) {
            refuse(session, AuthResult.LOCKED, done, password);
            return;
        }
        delayed(decision, () -> compute(session, done, () -> {
            if (PasswordHasher.verify(password, account.hash())) {
                policy.success(key, session.address());
                if (account.mustChange()) {
                    waitFor(store.forgetRemembered(key));
                    return AuthResult.MUST_CHANGE;
                }
                rememberEntry(account, session);
                return AuthResult.OK;
            }
            return failed(key, session.address());
        }, null, password));
    }

    // -------------------------------------------------------------------------------- changement de mot de passe

    /**
     * Change le mot de passe de la session : autorisé à une session connectée ({@code /motdepasse}) ou qui vient de se
     * connecter avec un mot de passe provisoire. Une session gelée qui n'a pas prouvé son mot de passe ne change rien.
     */
    public void change(AuthSession session, char[] oldPassword, char[] newPassword, Consumer<AuthResult> done) {
        if (!begin(session, done, oldPassword, newPassword)) {
            return;
        }
        String name = session.name();
        if (!session.authenticated() && !session.mustChangePending()) {
            refuse(session, AuthResult.BAD_CREDENTIALS, done, oldPassword, newPassword);
            return;
        }
        if (store.blocked()) {
            refuse(session, AuthResult.BLOCKED, done, oldPassword, newPassword);
            return;
        }
        String key = AuthRules.key(name);
        Optional<Account> found = store.find(key);
        if (found.isEmpty() || !found.get().name().equals(name)) {
            refuse(session, AuthResult.NEED_REGISTER, done, oldPassword, newPassword);
            return;
        }
        Account account = found.get();
        if (AuthRules.check(newPassword, name).isPresent() || Arrays.equals(oldPassword, newPassword)) {
            refuse(session, AuthResult.WEAK_PASSWORD, done, oldPassword, newPassword);
            return;
        }
        Decision decision = policy.canTry(key, session.address());
        if (!decision.allowed()) {
            refuse(session, AuthResult.LOCKED, done, oldPassword, newPassword);
            return;
        }
        delayed(decision, () -> compute(session, done, () -> {
            if (!PasswordHasher.verify(oldPassword, account.hash())) {
                return failed(key, session.address());
            }
            policy.success(key, session.address());
            Account changed = new Account(account.name(), PasswordHasher.hash(newPassword), account.createdAt(), false,
                    entry(session));
            if (waitFor(store.replaceIfCurrent(account, changed))) {
                return AuthResult.OK;
            }
            // Le compte n'est plus celui dont le mot de passe vient d'être vérifié (réinitialisation du staff, autre
            // changement) : cette vérification est périmée, on ne l'applique pas.
            return store.find(key).map(current -> !AccountStore.samePassword(current, account)).orElse(false)
                    ? AuthResult.BAD_CREDENTIALS : AuthResult.BLOCKED;
        }, null, oldPassword, newPassword));
    }

    // ------------------------------------------------------------------------------------------------------ staff

    /** Crée un compte à mot de passe provisoire (changement obligatoire). Un pseudo réservé est permis : c'est la voie du staff. */
    public void createByStaff(String name, char[] temporary, Consumer<AuthResult> done) {
        if (store.blocked()) {
            staffRefuse(AuthResult.BLOCKED, done, temporary);
            return;
        }
        if (!AuthRules.validName(name)) {
            staffRefuse(AuthResult.NAME_INVALID, done, temporary);
            return;
        }
        if (!store.reserve(name)) {
            staffRefuse(AuthResult.NAME_RESERVED, done, temporary);
            return;
        }
        staffCompute(done, () -> {
            Account account = new Account(name, PasswordHasher.hash(temporary), now.getAsLong(), true);
            return writeNew(account) ? AuthResult.OK : AuthResult.BLOCKED;
        }, () -> store.release(name), temporary);
    }

    /** Remplace le mot de passe d'un compte existant par un mot de passe provisoire et lève ses verrous. Ne supprime rien. */
    public void resetByStaff(String name, char[] temporary, Consumer<AuthResult> done) {
        if (store.blocked()) {
            staffRefuse(AuthResult.BLOCKED, done, temporary);
            return;
        }
        Optional<Account> found = AuthRules.validName(name) ? store.find(AuthRules.key(name)) : Optional.empty();
        if (found.isEmpty()) {
            staffRefuse(AuthResult.NEED_REGISTER, done, temporary);
            return;
        }
        Account account = found.get();
        // La porte se ferme à la demande, sans attendre le calcul du mot de passe provisoire.
        store.forgetRemembered(AuthRules.key(account.name()));
        staffCompute(done, () -> {
            Account reset = new Account(account.name(), PasswordHasher.hash(temporary), account.createdAt(), true);
            if (!writeReplace(reset)) {
                return AuthResult.BLOCKED;
            }
            policy.unlock(AuthRules.key(account.name()));
            return AuthResult.OK;
        }, null, temporary);
    }

    public void unlock(String key) {
        policy.unlock(key);
    }

    // --------------------------------------------------------------------------------------------------- internes

    /** Un échec : compté, puis {@code LOCKED} si c'est lui qui verrouille, sinon {@code BAD_CREDENTIALS}. */
    private AuthResult failed(String key, String address) {
        policy.failure(key, address);
        return policy.canTry(key, address).allowed() ? AuthResult.BAD_CREDENTIALS : AuthResult.LOCKED;
    }

    private boolean writeNew(Account account) {
        return waitFor(store.commit(account));
    }

    private boolean writeReplace(Account account) {
        return waitFor(store.replace(account));
    }

    private static boolean waitFor(java.util.concurrent.CompletableFuture<Boolean> future) {
        try {
            return future.get(WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (java.util.concurrent.ExecutionException | TimeoutException e) {
            return false;
        }
    }

    /** Prend la demande de la session. Faux (et déjà répondu) si la session est fermée ou occupée. */
    private boolean begin(AuthSession session, Consumer<AuthResult> done, char[]... secrets) {
        if (session.closed()) {
            wipe(secrets);
            return false;
        }
        if (!session.beginRequest()) {
            wipe(secrets);
            serverThread.execute(() -> {
                if (!session.closed()) {
                    done.accept(AuthResult.BUSY);
                }
            });
            return false;
        }
        return true;
    }

    private void delayed(Decision decision, Runnable start) {
        if (decision.waitMillis() > 0) {
            scheduler.schedule(decision.waitMillis(), start);
        } else {
            start.run();
        }
    }

    /** Réponse immédiate, sans calcul : libère la demande puis répond sur le fil serveur. */
    private void refuse(AuthSession session, AuthResult result, Consumer<AuthResult> done, char[]... secrets) {
        wipe(secrets);
        finish(session, result, done);
    }

    /** Lance le travail sur le pool de calcul ; pool saturé : {@code BUSY}. {@code onRejected} défait ce qui a été réservé. */
    private void compute(AuthSession session, Consumer<AuthResult> done, Supplier<AuthResult> work,
                         Runnable onRejected, char[]... secrets) {
        try {
            hashPool.execute(() -> {
                AuthResult result;
                try {
                    result = work.get();
                } catch (RuntimeException e) {
                    Reference.LOGGER.error("Échec du calcul d'authentification : {}", e.toString());
                    result = AuthResult.BLOCKED;
                } finally {
                    wipe(secrets);
                }
                finish(session, result, done);
            });
        } catch (RejectedExecutionException e) {
            if (onRejected != null) {
                onRejected.run();
            }
            refuse(session, AuthResult.BUSY, done, secrets);
        }
    }

    private void finish(AuthSession session, AuthResult result, Consumer<AuthResult> done) {
        serverThread.execute(() -> {
            session.endRequest();
            if (session.closed()) {
                return;
            }
            if (result == AuthResult.OK) {
                session.authenticate();
            } else if (result == AuthResult.MUST_CHANGE) {
                session.markMustChange();
            }
            done.accept(result);
        });
    }

    private void staffRefuse(AuthResult result, Consumer<AuthResult> done, char[] secret) {
        wipe(secret);
        serverThread.execute(() -> done.accept(result));
    }

    private void staffCompute(Consumer<AuthResult> done, Supplier<AuthResult> work, Runnable onRejected, char[] secret) {
        try {
            hashPool.execute(() -> {
                AuthResult result;
                try {
                    result = work.get();
                } catch (RuntimeException e) {
                    Reference.LOGGER.error("Échec du calcul d'authentification (staff) : {}", e.toString());
                    result = AuthResult.BLOCKED;
                } finally {
                    wipe(secret);
                }
                AuthResult out = result;
                serverThread.execute(() -> done.accept(out));
            });
        } catch (RejectedExecutionException e) {
            if (onRejected != null) {
                onRejected.run();
            }
            staffRefuse(AuthResult.BUSY, done, secret);
        }
    }

    private static void wipe(char[]... secrets) {
        for (char[] secret : secrets) {
            if (secret != null) {
                Arrays.fill(secret, '\0');
            }
        }
    }
}
