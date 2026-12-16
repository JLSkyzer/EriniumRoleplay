package fr.eriniumgroup.roleplay.auth.data;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.eriniumgroup.roleplay.auth.data.PasswordHasher.Hash;
import fr.eriniumgroup.roleplay.auth.logic.AuthRules;
import fr.eriniumgroup.roleplay.core.Reference;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Base64;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

/**
 * Les comptes, rangés dans un seul fichier JSON versionné, <strong>hors du monde</strong>
 * ({@code <serveur>/erinium_roleplay/auth/accounts.json}).
 *
 * <ul>
 *   <li><b>Fermeture sûre</b> : un fichier présent mais illisible (JSON cassé, version inconnue, champ manquant, clé en
 *   double, fichier vide) <em>bloque</em> le magasin. Il ne devient jamais « aucun compte » : on ne laisse pas
 *   s'inscrire un inconnu sous le pseudo d'un joueur dont le compte est dans un fichier abîmé. Le fichier n'est alors
 *   jamais réécrit. Un fichier absent est un serveur neuf : magasin vide, non bloqué.</li>
 *   <li><b>Réservation atomique</b> : {@link #reserve} prend le pseudo (sa clé et son squelette) avant tout calcul coûteux ;
 *   deux inscriptions simultanées ne peuvent pas obtenir le même pseudo. Si l'écriture échoue, la réservation est annulée.</li>
 *   <li><b>Écriture</b> : sur l'exécuteur fourni (un seul fil), fichier temporaire synchronisé sur le disque puis
 *   renommage atomique ; le fichier précédent reste intact en cas d'échec. La mémoire n'est mise à jour qu'une fois
 *   l'écriture réussie.</li>
 * </ul>
 */
public final class AccountStore {

    public static final int FORMAT_VERSION = 1;

    /** Ce qui écrit réellement le fichier ; remplaçable par un essai pour simuler une panne de disque. */
    @FunctionalInterface
    public interface Persist {
        void write(Path target, byte[] data) throws IOException;
    }

    private final Path file;
    private final Executor writer;
    private final Persist persist;
    private final Object lock = new Object();
    private final Map<String, Account> accounts = new LinkedHashMap<>();
    private final Set<String> reserved = new HashSet<>();
    /** Squelettes (voir {@link AuthRules#skeleton}) des comptes et des réservations en cours. */
    private final Set<String> skeletons = new HashSet<>();
    private final boolean blocked;

    private AccountStore(Path file, Executor writer, Persist persist, boolean blocked) {
        this.file = file;
        this.writer = writer;
        this.persist = persist;
        this.blocked = blocked;
    }

    public static AccountStore load(Path file, Executor writer) {
        return load(file, writer, AccountStore::writeAtomically);
    }

    public static AccountStore load(Path file, Executor writer, Persist persist) {
        if (!Files.exists(file)) {
            return new AccountStore(file, writer, persist, false);
        }
        try {
            Map<String, Account> read = parse(Files.readAllBytes(file));
            AccountStore store = new AccountStore(file, writer, persist, false);
            for (Map.Entry<String, Account> entry : read.entrySet()) {
                store.accounts.put(entry.getKey(), entry.getValue());
                store.skeletons.add(AuthRules.skeleton(entry.getValue().name()));
            }
            return store;
        } catch (IOException | RuntimeException e) {
            Reference.LOGGER.error("Fichier des comptes illisible ({}) : la connexion par mot de passe est BLOQUEE "
                    + "jusqu'à sa réparation. Le fichier n'est pas modifié. Cause : {}", file, e.toString());
            return new AccountStore(file, writer, persist, true);
        }
    }

    /** Vrai si le fichier existait mais n'a pas pu être lu : plus aucune inscription ni connexion. */
    public boolean blocked() {
        return blocked;
    }

    public Optional<Account> find(String key) {
        if (blocked) {
            return Optional.empty();
        }
        synchronized (lock) {
            return Optional.ofNullable(accounts.get(key));
        }
    }

    public int count() {
        synchronized (lock) {
            return accounts.size();
        }
    }

    /** Prend le pseudo. Faux s'il est déjà pris, déjà réservé, ressemble à un autre (casse, l/I/1, O/0) ou si le magasin est bloqué. */
    public boolean reserve(String name) {
        if (blocked) {
            return false;
        }
        String skeleton = AuthRules.skeleton(name);
        synchronized (lock) {
            if (skeletons.contains(skeleton)) {
                return false;
            }
            skeletons.add(skeleton);
            reserved.add(AuthRules.key(name));
            return true;
        }
    }

    /** Rend un pseudo réservé et non enregistré. Sans effet sur un compte existant. */
    public void release(String name) {
        synchronized (lock) {
            unreserve(name);
        }
    }

    /** Enregistre le compte d'un pseudo réservé. Faux (et réservation annulée) si l'écriture échoue. */
    public CompletableFuture<Boolean> commit(Account account) {
        String key = AuthRules.key(account.name());
        synchronized (lock) {
            if (blocked || !reserved.contains(key)) {
                return CompletableFuture.completedFuture(false);
            }
        }
        try {
            return CompletableFuture.supplyAsync(() -> {
                if (!write(key, account)) {
                    release(account.name());
                    return false;
                }
                synchronized (lock) {
                    accounts.put(key, account);
                    reserved.remove(key);
                }
                return true;
            }, writer);
        } catch (RejectedExecutionException e) {
            release(account.name());
            return CompletableFuture.completedFuture(false);
        }
    }

    /** Remplace un compte existant (changement de mot de passe, réinitialisation). Faux si inconnu ou si l'écriture échoue. */
    public CompletableFuture<Boolean> replace(Account account) {
        String key = AuthRules.key(account.name());
        synchronized (lock) {
            if (blocked || !accounts.containsKey(key)) {
                return CompletableFuture.completedFuture(false);
            }
        }
        try {
            return CompletableFuture.supplyAsync(() -> {
                if (!write(key, account)) {
                    return false;
                }
                synchronized (lock) {
                    accounts.put(key, account);
                }
                return true;
            }, writer);
        } catch (RejectedExecutionException e) {
            return CompletableFuture.completedFuture(false);
        }
    }

    /**
     * Remplace un compte seulement s'il est toujours celui que l'appelant a lu. Une réinitialisation du staff, ou un autre
     * changement, passé entre la lecture et l'écriture l'emporte : un changement périmé ne la défait pas.
     */
    public CompletableFuture<Boolean> replaceIfCurrent(Account expected, Account next) {
        String key = AuthRules.key(next.name());
        synchronized (lock) {
            if (blocked || accounts.get(key) != expected) {
                return CompletableFuture.completedFuture(false);
            }
        }
        try {
            return CompletableFuture.supplyAsync(() -> {
                synchronized (lock) {
                    if (accounts.get(key) != expected) {
                        return false;
                    }
                }
                if (!write(key, next)) {
                    return false;
                }
                synchronized (lock) {
                    accounts.put(key, next);
                }
                return true;
            }, writer);
        } catch (RejectedExecutionException e) {
            return CompletableFuture.completedFuture(false);
        }
    }

    private void unreserve(String name) {
        String key = AuthRules.key(name);
        if (reserved.remove(key)) {
            skeletons.remove(AuthRules.skeleton(name));
        }
    }

    /** Écrit le fichier tel qu'il serait avec ce compte en plus (ou remplacé) ; la mémoire n'est pas touchée. */
    private boolean write(String key, Account account) {
        Map<String, Account> candidate;
        synchronized (lock) {
            candidate = new LinkedHashMap<>(accounts);
        }
        candidate.put(key, account);
        try {
            persist.write(file, serialize(candidate));
            return true;
        } catch (IOException | RuntimeException e) {
            Reference.LOGGER.error("Écriture du fichier des comptes impossible ({}) : {}", file, e.toString());
            return false;
        }
    }

    private static byte[] serialize(Map<String, Account> accounts) {
        JsonArray list = new JsonArray();
        for (Account account : accounts.values()) {
            JsonObject entry = new JsonObject();
            entry.addProperty("name", account.name());
            entry.addProperty("salt", Base64.getEncoder().encodeToString(account.hash().salt()));
            entry.addProperty("hash", Base64.getEncoder().encodeToString(account.hash().hash()));
            entry.addProperty("iterations", account.hash().iterations());
            entry.addProperty("createdAt", account.createdAt());
            entry.addProperty("mustChange", account.mustChange());
            list.add(entry);
        }
        JsonObject root = new JsonObject();
        root.addProperty("format-version", FORMAT_VERSION);
        root.add("accounts", list);
        return new GsonBuilder().setPrettyPrinting().create().toJson(root).getBytes(StandardCharsets.UTF_8);
    }

    /** Relit le fichier ; toute anomalie lève une exception (le magasin se bloque). */
    private static Map<String, Account> parse(byte[] data) {
        JsonObject root = JsonParser.parseString(new String(data, StandardCharsets.UTF_8)).getAsJsonObject();
        int version = root.get("format-version").getAsInt();
        if (version != FORMAT_VERSION) {
            throw new IllegalStateException("version de format inconnue : " + version);
        }
        Map<String, Account> read = new LinkedHashMap<>();
        for (JsonElement element : root.getAsJsonArray("accounts")) {
            JsonObject entry = element.getAsJsonObject();
            String name = entry.get("name").getAsString();
            if (!AuthRules.validName(name)) {
                throw new IllegalStateException("pseudo invalide dans le fichier");
            }
            Hash hash = new Hash(entry.get("iterations").getAsInt(),
                    Base64.getDecoder().decode(entry.get("salt").getAsString()),
                    Base64.getDecoder().decode(entry.get("hash").getAsString()));
            Account account = new Account(name, hash, entry.get("createdAt").getAsLong(),
                    entry.get("mustChange").getAsBoolean());
            if (read.put(AuthRules.key(name), account) != null) {
                throw new IllegalStateException("pseudo en double dans le fichier");
            }
        }
        return read;
    }

    /** Fichier temporaire synchronisé sur le disque, puis renommage atomique par-dessus le précédent. */
    private static void writeAtomically(Path target, byte[] data) throws IOException {
        Files.createDirectories(target.getParent());
        Path temporary = target.resolveSibling(target.getFileName() + ".tmp");
        try {
            try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
                ByteBuffer buffer = ByteBuffer.wrap(data);
                while (buffer.hasRemaining()) {
                    channel.write(buffer);
                }
                channel.force(true);
            }
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
