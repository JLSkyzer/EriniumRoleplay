package fr.eriniumgroup.roleplay.auth.logic;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Les règles des pseudos et des mots de passe : pures, sans accès à Minecraft, testables seules.
 * Un pseudo valide fait 3 à 16 caractères parmi lettres ASCII, chiffres et soulignement : la validation est faite ici,
 * sans compter sur Minecraft, car l'identifiant hors ligne d'un joueur est dérivé de son pseudo exact.
 */
public final class AuthRules {

    public static final int PASSWORD_MIN = 8;
    public static final int PASSWORD_MAX = 128;

    /** Au-delà, un mot de passe n'est plus comparé à la liste (aucun mot courant n'est aussi long). */
    private static final int COMMON_MAX_LENGTH = 32;

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");

    /** Pourquoi un mot de passe est refusé ; une valeur absente signifie « accepté ». */
    public enum PasswordProblem {
        TOO_SHORT, TOO_LONG, SAME_AS_NAME, COMMON, INVALID_CHARACTER
    }

    private AuthRules() {
    }

    public static boolean validName(String name) {
        return name != null && NAME.matcher(name).matches();
    }

    /** La clé de recherche d'un pseudo : minuscules, indépendante de la langue du système (« I » reste « i » en turc). */
    public static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }

    /**
     * Le pseudo tel qu'on le lit à l'œil : {@code l}, {@code I}, {@code 1} se confondent, {@code O} et {@code 0} aussi.
     * Deux pseudos de même squelette ne peuvent pas être inscrits ensemble : on se ferait passer pour quelqu'un d'autre.
     */
    public static String skeleton(String name) {
        char[] chars = key(name).toCharArray();
        for (int i = 0; i < chars.length; i++) {
            chars[i] = switch (chars[i]) {
                case 'i', '1' -> 'l';
                case '0' -> 'o';
                default -> chars[i];
            };
        }
        return new String(chars);
    }

    /** Le premier défaut d'un mot de passe, ou rien s'il est accepté. Le tableau n'est ni modifié ni conservé. */
    public static Optional<PasswordProblem> check(char[] password, String name) {
        if (password.length < PASSWORD_MIN) {
            return Optional.of(PasswordProblem.TOO_SHORT);
        }
        if (password.length > PASSWORD_MAX) {
            return Optional.of(PasswordProblem.TOO_LONG);
        }
        for (char c : password) {
            if (Character.isISOControl(c)) {
                return Optional.of(PasswordProblem.INVALID_CHARACTER);
            }
        }
        if (sameAsName(password, name)) {
            return Optional.of(PasswordProblem.SAME_AS_NAME);
        }
        if (password.length <= COMMON_MAX_LENGTH
                && CommonPasswords.LIST.contains(new String(password).toLowerCase(Locale.ROOT))) {
            return Optional.of(PasswordProblem.COMMON);
        }
        return Optional.empty();
    }

    private static boolean sameAsName(char[] password, String name) {
        if (name == null || password.length != name.length()) {
            return false;
        }
        for (int i = 0; i < password.length; i++) {
            if (Character.toLowerCase(password[i]) != Character.toLowerCase(name.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    /** La liste des mots de passe courants, lue une fois ; jamais vide, sinon le chargement échoue clairement. */
    private static final class CommonPasswords {
        private static final Set<String> LIST = load();

        private static Set<String> load() {
            String path = "/data/erinium_roleplay/auth/common-passwords.txt";
            try (InputStream in = AuthRules.class.getResourceAsStream(path)) {
                if (in == null) {
                    throw new IllegalStateException("Liste des mots de passe courants introuvable : " + path);
                }
                Set<String> words = new HashSet<>();
                new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)).lines()
                        .map(String::trim).filter(line -> !line.isEmpty())
                        .forEach(line -> words.add(line.toLowerCase(Locale.ROOT)));
                if (words.isEmpty()) {
                    throw new IllegalStateException("Liste des mots de passe courants vide : " + path);
                }
                return Set.copyOf(words);
            } catch (IOException e) {
                throw new IllegalStateException("Liste des mots de passe courants illisible : " + path, e);
            }
        }
    }
}
