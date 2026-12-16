package fr.eriniumgroup.roleplay.auth;

import fr.eriniumgroup.roleplay.auth.logic.AuthRules;
import fr.eriniumgroup.roleplay.auth.logic.AuthRules.PasswordProblem;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthRulesTest {

    private static Optional<PasswordProblem> check(String password, String name) {
        return AuthRules.check(password.toCharArray(), name);
    }

    @Test
    void validNameAcceptsLettersDigitsUnderscoreFrom3To16() {
        assertTrue(AuthRules.validName("Ab_9"));
        assertTrue(AuthRules.validName("abc"));
        assertTrue(AuthRules.validName("A".repeat(16)));
    }

    @Test
    void validNameRejectsSpacesUnicodeAndBadLength() {
        assertFalse(AuthRules.validName(null));
        assertFalse(AuthRules.validName("ab"));
        assertFalse(AuthRules.validName("A".repeat(17)));
        assertFalse(AuthRules.validName("Bob !"));
        assertFalse(AuthRules.validName("Bőb"));
        assertFalse(AuthRules.validName("Bob\n"));
    }

    @Test
    void keyIsLowerCaseRootLocale() {
        assertEquals("bob", AuthRules.key("BOB"));
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr"));
            assertEquals("i", AuthRules.key("I"));
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test
    void skeletonMergesLookalikes() {
        assertEquals(AuthRules.skeleton("Bob"), AuthRules.skeleton("B0b"));
        assertEquals(AuthRules.skeleton("Il1"), AuthRules.skeleton("lll"));
        assertEquals(AuthRules.skeleton("Alice"), AuthRules.skeleton("A1ice"));
        assertNotEquals(AuthRules.skeleton("Bob"), AuthRules.skeleton("Rob"));
    }

    @Test
    void passwordTooShortAndTooLong() {
        assertEquals(Optional.of(PasswordProblem.TOO_SHORT), check("Zq7!kxP", "Alice"));
        assertEquals(Optional.of(PasswordProblem.TOO_LONG), check("Zq7!kxP2".repeat(16) + "x", "Alice"));
        assertEquals(Optional.empty(), check("Zq7!kxP2", "Alice"));
        assertEquals(Optional.empty(), check("Zq7!kxP2".repeat(16), "Alice"));
    }

    @Test
    void passwordEqualToNameIgnoringCase() {
        assertEquals(Optional.of(PasswordProblem.SAME_AS_NAME), check("killian2026", "Killian2026"));
    }

    @Test
    void commonPasswordsRefused() {
        assertEquals(Optional.of(PasswordProblem.COMMON), check("password", "Alice"));
        assertEquals(Optional.of(PasswordProblem.COMMON), check("12345678", "Alice"));
        assertEquals(Optional.of(PasswordProblem.COMMON), check("azertyuiop", "Alice"));
        assertEquals(Optional.of(PasswordProblem.COMMON), check("PASSWORD", "Alice"));
    }

    @Test
    void controlCharactersRefused() {
        assertEquals(Optional.of(PasswordProblem.INVALID_CHARACTER), check("Zq7!kxP2\0", "Alice"));
        assertEquals(Optional.of(PasswordProblem.INVALID_CHARACTER), check("Zq7!kx\nP2", "Alice"));
        assertEquals(Optional.empty(), check("Zq7!kxP2 éè €", "Alice"), "accents, espace et euro restent permis");
    }

    @Test
    void commonListHasAtLeast200Entries() throws IOException {
        try (InputStream in = AuthRulesTest.class.getResourceAsStream("/data/erinium_roleplay/auth/common-passwords.txt")) {
            assertTrue(in != null, "ressource absente");
            long lines = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)).lines()
                    .filter(line -> !line.isBlank()).count();
            assertTrue(lines >= 200, "entrees : " + lines);
        }
    }

    @Test
    void checkDoesNotKeepOrChangeThePassword() {
        char[] password = "Zq7!kxP2".toCharArray();
        AuthRules.check(password, "Alice");
        assertEquals("Zq7!kxP2", new String(password));
    }
}
