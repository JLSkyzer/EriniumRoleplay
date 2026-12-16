package fr.eriniumgroup.roleplay.auth;

import fr.eriniumgroup.roleplay.auth.data.PasswordHasher;
import fr.eriniumgroup.roleplay.auth.data.PasswordHasher.Hash;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PasswordHasherTest {

    @Test
    void verifyAcceptsRightPasswordOnly() {
        Hash hash = PasswordHasher.hash("Zq7!kxP2".toCharArray());
        assertTrue(PasswordHasher.verify("Zq7!kxP2".toCharArray(), hash));
        assertFalse(PasswordHasher.verify("Zq7!kxP3".toCharArray(), hash));
        assertFalse(PasswordHasher.verify("zq7!kxp2".toCharArray(), hash));
    }

    @Test
    void twoHashesOfSamePasswordDiffer() {
        Hash first = PasswordHasher.hash("Zq7!kxP2".toCharArray());
        Hash second = PasswordHasher.hash("Zq7!kxP2".toCharArray());
        assertFalse(Arrays.equals(first.salt(), second.salt()));
        assertFalse(Arrays.equals(first.hash(), second.hash()));
    }

    @Test
    void hashStoresParameters() {
        Hash hash = PasswordHasher.hash("Zq7!kxP2".toCharArray());
        assertEquals(600_000, hash.iterations());
        assertEquals(16, hash.salt().length);
        assertEquals(32, hash.hash().length);
    }

    @Test
    void verifyIsFalseOnEmptyAndNullBytes() {
        Hash hash = PasswordHasher.hash("Zq7!kxP2".toCharArray());
        assertFalse(PasswordHasher.verify(new char[0], hash));
        assertFalse(PasswordHasher.verify("Zq7!kxP2\0".toCharArray(), hash));
    }

    @Test
    void hashRefusesNulBecauseHmacPadsKeysWithZeros() {
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> PasswordHasher.hash("Zq7!kxP2\0".toCharArray(), 1_000));
    }

    @Test
    void verifyUsesTheStoredIterationCount() {
        Hash weak = PasswordHasher.hash("Zq7!kxP2".toCharArray(), 1_000);
        assertEquals(1_000, weak.iterations());
        assertTrue(PasswordHasher.verify("Zq7!kxP2".toCharArray(), weak));
    }

    @Test
    void verifyRefusesNonsenseParameters() {
        Hash good = PasswordHasher.hash("Zq7!kxP2".toCharArray(), 1_000);
        assertFalse(PasswordHasher.verify("Zq7!kxP2".toCharArray(), new Hash(0, good.salt(), good.hash())));
        assertFalse(PasswordHasher.verify("Zq7!kxP2".toCharArray(), new Hash(-5, good.salt(), good.hash())));
        assertFalse(PasswordHasher.verify("Zq7!kxP2".toCharArray(), new Hash(1_000, new byte[0], good.hash())));
        assertFalse(PasswordHasher.verify("Zq7!kxP2".toCharArray(), new Hash(1_000, good.salt(), new byte[0])));
    }

    @Test
    void hashDoesNotKeepOrChangeThePassword() {
        char[] password = "Zq7!kxP2".toCharArray();
        PasswordHasher.hash(password, 1_000);
        assertArrayEquals("Zq7!kxP2".toCharArray(), password);
    }

    @Test
    void toStringNeverShowsTheBytes() {
        Hash hash = PasswordHasher.hash("Zq7!kxP2".toCharArray(), 1_000);
        String text = hash.toString();
        assertFalse(text.contains(Arrays.toString(hash.hash())));
        assertFalse(text.contains(java.util.Base64.getEncoder().encodeToString(hash.hash())));
    }
}
