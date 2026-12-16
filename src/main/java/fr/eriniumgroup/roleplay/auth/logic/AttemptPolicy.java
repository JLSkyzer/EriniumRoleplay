package fr.eriniumgroup.roleplay.auth.logic;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.LongSupplier;

/**
 * La politique d'essais, de verrouillage et de saturation : pure (horloge injectée), en mémoire, sans Minecraft.
 *
 * <ul>
 *   <li><b>Verrouillage par couple (pseudo, adresse)</b> : {@code maxFailures} échecs → verrou de {@code baseLockMillis},
 *   doublé à chaque verrou suivant. Un attaquant depuis une autre adresse ne verrouille donc pas le propriétaire.</li>
 *   <li><b>Ralentissement par pseudo</b> : chaque échec récent (10 minutes), quelle que soit l'adresse, ajoute 100 ms
 *   d'attente, plafonnée à 5 s. Il ne bloque <em>jamais</em> : on ne laisse pas le pseudo d'un joueur se faire
 *   verrouiller depuis l'extérieur.</li>
 *   <li><b>Plafond par adresse</b> : au plus {@code ipFailuresPer10Min} échecs en 10 minutes glissantes, toutes
 *   cibles confondues (0 = aucun plafond). Les adresses IPv6 sont regroupées par /64.</li>
 *   <li><b>Saturation</b> : sessions non connectées par adresse, inscriptions par adresse et par jour, nombre de comptes.</li>
 * </ul>
 *
 * Les échecs oubliés après une heure sans nouvel échec, le doublement des verrous après 24 h d'inactivité ;
 * les cartes sont bornées (les plus anciennes entrées sont éliminées), une attaque ne peut pas gonfler la mémoire.
 */
public final class AttemptPolicy {

    private static final long MINUTE = 60_000L;
    private static final long WINDOW = 10 * MINUTE;
    private static final long FAILURE_MEMORY = 60 * MINUTE;
    private static final long LOCK_MEMORY = 24 * 60 * MINUTE;
    private static final long REGISTRATION_WINDOW = 24 * 60 * MINUTE;
    private static final long SLOWDOWN_STEP = 100L;
    private static final long SLOWDOWN_MAX = 5_000L;
    private static final long PURGE_EVERY = MINUTE;
    private static final int MAX_ENTRIES = 10_000;

    /** Les réglages ; {@code ipFailuresPer10Min} à 0 désactive le plafond par adresse. */
    public record Settings(int maxFailures, long baseLockMillis, int ipFailuresPer10Min, int maxPendingPerAddress,
                           int registrationsPerAddressPerDay, int maxAccounts) {
        public static Settings defaults() {
            return new Settings(5, 5 * MINUTE, 20, 2, 3, 5_000);
        }
    }

    /** Peut-on essayer ? Si oui, {@code waitMillis} est l'attente à imposer avant de répondre ; sinon le temps avant la reprise. */
    public record Decision(boolean allowed, long waitMillis) {
    }

    private static final class Pair {
        int failures;
        long lastFailure;
        long lastActivity;
        long lockedUntil;
        int lockCount;
    }

    private final LongSupplier clock;
    private final Settings settings;
    private final Map<String, Pair> pairs = bounded();
    private final Map<String, Deque<Long>> keyFailures = bounded();
    private final Map<String, Deque<Long>> addressFailures = bounded();
    private final Map<String, Deque<Long>> registrations = bounded();
    private long lastPurge;

    public AttemptPolicy(LongSupplier nowMillis, Settings settings) {
        this.clock = nowMillis;
        this.settings = settings;
        this.lastPurge = nowMillis.getAsLong();
    }

    private static <V> Map<String, V> bounded() {
        return new LinkedHashMap<>() {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, V> eldest) {
                return size() > MAX_ENTRIES;
            }
        };
    }

    public synchronized Decision canTry(String key, String address) {
        long now = clock.getAsLong();
        String where = addressKey(address);
        Pair pair = pairs.get(pairKey(key, where));
        if (pair != null && pair.lockedUntil > now) {
            return new Decision(false, pair.lockedUntil - now);
        }
        if (settings.ipFailuresPer10Min() > 0) {
            Deque<Long> recent = recent(addressFailures, where, now, WINDOW);
            if (recent.size() >= settings.ipFailuresPer10Min()) {
                return new Decision(false, recent.peekFirst() + WINDOW - now);
            }
        }
        long slowdown = Math.min(SLOWDOWN_MAX, SLOWDOWN_STEP * recent(keyFailures, key, now, WINDOW).size());
        return new Decision(true, slowdown);
    }

    public synchronized void failure(String key, String address) {
        long now = clock.getAsLong();
        purgeIfDue(now);
        String where = addressKey(address);
        String pairKey = pairKey(key, where);
        Pair pair = pairs.computeIfAbsent(pairKey, k -> new Pair());
        if (now - pair.lastFailure > FAILURE_MEMORY) {
            pair.failures = 0;
        }
        if (now - pair.lastActivity > LOCK_MEMORY) {
            pair.lockCount = 0;
        }
        pair.failures++;
        pair.lastFailure = now;
        pair.lastActivity = now;
        if (pair.failures >= settings.maxFailures()) {
            pair.lockedUntil = now + (settings.baseLockMillis() << Math.min(pair.lockCount, 20));
            pair.lockCount++;
            pair.failures = 0;
        }
        recent(keyFailures, key, now, WINDOW).addLast(now);
        recent(addressFailures, where, now, WINDOW).addLast(now);
    }

    /** Une connexion réussie remet le couple à zéro, doublement des verrous compris. */
    public synchronized void success(String key, String address) {
        pairs.remove(pairKey(key, addressKey(address)));
    }

    /** Le staff lève tous les verrous d'un pseudo, quelle que soit l'adresse. */
    public synchronized void unlock(String key) {
        pairs.keySet().removeIf(k -> k.startsWith(key + "\n"));
        keyFailures.remove(key);
    }

    /** Trop de sessions non connectées depuis cette adresse ? {@code pendingFromAddress} : celles déjà ouvertes. */
    public boolean allowSession(String address, int pendingFromAddress) {
        return pendingFromAddress < settings.maxPendingPerAddress();
    }

    public synchronized boolean allowRegistration(String address, int accountCount) {
        if (accountCount >= settings.maxAccounts()) {
            return false;
        }
        long now = clock.getAsLong();
        return recent(registrations, addressKey(address), now, REGISTRATION_WINDOW).size()
                < settings.registrationsPerAddressPerDay();
    }

    /**
     * Prend une inscription du quota de l'adresse, tout de suite et non quand le compte est écrit : des demandes en file
     * se comptent les unes les autres. Faux si le quota est atteint.
     */
    public synchronized boolean takeRegistration(String address, int accountCount) {
        if (!allowRegistration(address, accountCount)) {
            return false;
        }
        registered(address);
        return true;
    }

    /** Rend l'inscription prise par {@link #takeRegistration} quand le compte n'a finalement pas été créé. */
    public synchronized void refundRegistration(String address) {
        Deque<Long> taken = registrations.get(addressKey(address));
        if (taken != null) {
            taken.pollLast();
        }
    }

    public synchronized void registered(String address) {
        long now = clock.getAsLong();
        recent(registrations, addressKey(address), now, REGISTRATION_WINDOW).addLast(now);
    }

    /**
     * La clé d'une adresse : IPv4 telle quelle, IPv6 réduite à son préfixe /64 (une personne dispose d'un /64 entier :
     * sans regroupement, elle contournerait tout plafond par adresse). Accepte la forme de {@code SocketAddress.toString()}
     * (« /1.2.3.4:25565 », « /[2001:db8::1]:25565 ») ; ne fait jamais de résolution de nom.
     */
    public static String addressKey(String address) {
        String s = address.trim();
        if (s.startsWith("/")) {
            s = s.substring(1);
        }
        if (s.startsWith("[")) {
            int end = s.indexOf(']');
            if (end > 0) {
                s = s.substring(1, end);
            }
        } else if (s.indexOf(':') >= 0 && s.indexOf(':') == s.lastIndexOf(':')) {
            s = s.substring(0, s.indexOf(':'));
        }
        int zone = s.indexOf('%');
        if (zone >= 0) {
            s = s.substring(0, zone);
        }
        if (s.indexOf(':') < 0 || !s.matches("[0-9A-Fa-f:.]+")) {
            return s.toLowerCase(Locale.ROOT);
        }
        try {
            byte[] bytes = InetAddress.getByName(s).getAddress();
            if (bytes.length == 4) {
                return (bytes[0] & 0xFF) + "." + (bytes[1] & 0xFF) + "." + (bytes[2] & 0xFF) + "." + (bytes[3] & 0xFF);
            }
            StringBuilder prefix = new StringBuilder("v6");
            for (int i = 0; i < 8; i++) {
                prefix.append(i % 2 == 0 ? ':' : "").append(String.format("%02x", bytes[i]));
            }
            return prefix.toString();
        } catch (UnknownHostException e) {
            return s.toLowerCase(Locale.ROOT);
        }
    }

    private static String pairKey(String key, String where) {
        return key + "\n" + where;
    }

    /** Les horodatages encore dans la fenêtre, plus ancien en tête ; les expirés sont retirés. */
    private static Deque<Long> recent(Map<String, Deque<Long>> map, String id, long now, long window) {
        Deque<Long> times = map.computeIfAbsent(id, k -> new ArrayDeque<>());
        while (!times.isEmpty() && now - times.peekFirst() >= window) {
            times.pollFirst();
        }
        return times;
    }

    private void purgeIfDue(long now) {
        if (now - lastPurge < PURGE_EVERY) {
            return;
        }
        lastPurge = now;
        pairs.values().removeIf(p -> p.lockedUntil <= now && now - p.lastActivity > LOCK_MEMORY);
        keyFailures.values().removeIf(d -> expired(d, now, WINDOW));
        addressFailures.values().removeIf(d -> expired(d, now, WINDOW));
        registrations.values().removeIf(d -> expired(d, now, REGISTRATION_WINDOW));
    }

    private static boolean expired(Deque<Long> times, long now, long window) {
        return times.isEmpty() || now - times.peekLast() >= window;
    }
}
