package fr.eriniumgroup.roleplay.auth.data;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;

/**
 * L'empreinte d'un mot de passe : PBKDF2-HMAC-SHA256, 600 000 itérations, sel de 16 octets, empreinte de 32 octets
 * (JDK seul, aucune bibliothèque tierce). Les paramètres sont rangés avec l'empreinte : on peut les durcir plus tard
 * sans invalider les comptes existants.
 *
 * <p>Le calcul prend plusieurs centaines de millisecondes : il ne se fait <strong>jamais</strong> sur le fil du serveur,
 * c'est à l'appelant ({@code AuthService}) de choisir un autre fil.
 */
public final class PasswordHasher {

    public static final int ITERATIONS = 600_000;
    public static final int SALT_BYTES = 16;
    public static final int HASH_BYTES = 32;

    /** Borne haute acceptée à la relecture : un fichier trafiqué ne doit pas pouvoir geler le serveur. */
    static final int MAX_ITERATIONS = 10_000_000;

    private static final String ALGORITHM = "PBKDF2WithHmacSHA256";
    private static final SecureRandom RANDOM = new SecureRandom();

    private PasswordHasher() {
    }

    /** Une empreinte et ses paramètres. {@code toString()} ne montre jamais les octets. */
    public record Hash(int iterations, byte[] salt, byte[] hash) {
        @Override
        public String toString() {
            return "Hash[iterations=" + iterations + "]";
        }
    }

    public static Hash hash(char[] password) {
        return hash(password, ITERATIONS);
    }

    /** Variante à nombre d'itérations choisi (essais seulement : les comptes réels utilisent {@link #ITERATIONS}). */
    public static Hash hash(char[] password, int iterations) {
        if (hasNul(password)) {
            throw new IllegalArgumentException("Mot de passe avec un caractère nul");
        }
        byte[] salt = new byte[SALT_BYTES];
        RANDOM.nextBytes(salt);
        return new Hash(iterations, salt, derive(password, salt, iterations, HASH_BYTES));
    }

    /** Vrai si ce mot de passe produit l'empreinte rangée. Comparaison à temps constant. */
    public static boolean verify(char[] password, Hash stored) {
        if (hasNul(password) || stored == null || stored.salt() == null || stored.hash() == null
                || stored.iterations() < 1 || stored.iterations() > MAX_ITERATIONS
                || stored.salt().length == 0 || stored.hash().length == 0) {
            return false;
        }
        byte[] candidate = derive(password, stored.salt(), stored.iterations(), stored.hash().length);
        try {
            return MessageDigest.isEqual(candidate, stored.hash());
        } finally {
            Arrays.fill(candidate, (byte) 0);
        }
    }

    /**
     * HMAC complète la clé avec des zéros : « mdp » et « mdp\0 » donneraient la même empreinte. Un caractère nul n'est
     * donc jamais accepté, ni à l'inscription ni à la vérification.
     */
    private static boolean hasNul(char[] password) {
        for (char c : password) {
            if (c == 0) {
                return true;
            }
        }
        return false;
    }

    private static byte[] derive(char[] password, byte[] salt, int iterations, int bytes) {
        PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, bytes * 8);
        try {
            return SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Algorithme d'empreinte indisponible : " + ALGORITHM, e);
        } finally {
            spec.clearPassword();
        }
    }
}
