package fr.eriniumgroup.roleplay.auth;

import fr.eriniumgroup.roleplay.auth.logic.RememberRules;
import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.util.Optional;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les règles de la reconnexion par adresse : quelle adresse peut être retenue, et jusqu'à quand. */
class RememberRulesTest {

    private static final Predicate<InetAddress> NOT_OURS = address -> false;
    private static final long HOUR = 3_600_000L;

    private static Optional<String> eligible(String address) {
        return RememberRules.eligible(address, NOT_OURS, false);
    }

    @Test
    void anOrdinaryAddressIsKept() {
        assertEquals(Optional.of("203.0.113.7"), eligible("203.0.113.7"));
        assertTrue(eligible("2001:db8::1").isPresent());
    }

    @Test
    void loopbackAndUnspecifiedAddressesAreNeverKept() {
        for (String local : new String[] {"127.0.0.1", "127.8.8.8", "::1", "0:0:0:0:0:0:0:1", "::ffff:127.0.0.1",
                "0.0.0.0", "::"}) {
            assertEquals(Optional.empty(), eligible(local), local);
        }
    }

    @Test
    void anythingThatIsNotAnAddressIsUnknownAndNeverKept() {
        // Une partie solo (canal local), un canal d'essai, un nom d'hôte (jamais résolu) ou une forme abîmée.
        for (String unknown : new String[] {null, "", "  ", "local:e:1234", "embedded", "example.com", "localhost",
                "999.1.1.1", "1.2.3", "1.2.3.4:25565", "/203.0.113.7", "224.0.0.1", "ff02::1", "1:2:3"}) {
            assertEquals(Optional.empty(), eligible(unknown), String.valueOf(unknown));
        }
    }

    @Test
    void anAddressOfTheServerMachineItselfIsNeverKept() {
        // Un tunnel ou un proxy posé sur la même machine peut viser l'adresse du réseau au lieu de la boucle locale.
        Predicate<InetAddress> ours = address -> address.getHostAddress().equals("192.168.1.10");
        assertEquals(Optional.empty(), RememberRules.eligible("192.168.1.10", ours, true));
        assertEquals(Optional.of("192.168.1.11"), RememberRules.eligible("192.168.1.11", ours, true));
    }

    @Test
    void privateNetworkAddressesAreKeptOnlyWhenAsked() {
        // Derrière une passerelle, tout Internet arrive sous l'une d'elles.
        for (String address : new String[] {"10.0.0.5", "172.17.0.1", "192.168.1.20", "100.100.1.1", "169.254.3.4",
                "fe80::1", "fd12:3456::1"}) {
            assertEquals(Optional.empty(), eligible(address), address);
            assertTrue(RememberRules.eligible(address, NOT_OURS, true).isPresent(), address);
        }
        for (String open : new String[] {"100.63.255.255", "100.128.0.1", "172.32.0.1", "8.8.8.8"}) {
            assertTrue(eligible(open).isPresent(), open);
        }
    }

    @Test
    void theSameAddressWrittenDifferentlyGivesTheSameKey() {
        assertEquals(eligible("2001:db8::1"), eligible("2001:0DB8:0:0:0:0:0:1"));
        assertEquals(eligible("203.0.113.7"), eligible("::ffff:203.0.113.7"));
        assertEquals(RememberRules.eligible("fe80::1", NOT_OURS, true),
                RememberRules.eligible("fe80::1%12", NOT_OURS, true));
    }

    @Test
    void twoHostsOfTheSameIpv6PrefixAreTwoAddresses() {
        // « La même adresse » : pas le même préfixe /64, qu'un réseau partagé donnerait à des inconnus.
        assertFalse(eligible("2001:db8:1:1::2").equals(eligible("2001:db8:1:1::3")));
    }

    @Test
    void theMemoryLastsTheGivenDurationFromThePasswordEntry() {
        long at = 1_700_000_000_000L;
        assertTrue(RememberRules.stillValid(at, at, 24 * HOUR));
        assertTrue(RememberRules.stillValid(at, at + 24 * HOUR - 1, 24 * HOUR));
        assertFalse(RememberRules.stillValid(at, at + 24 * HOUR, 24 * HOUR), "à l'échéance, c'est fini");
        assertFalse(RememberRules.stillValid(at, at + 48 * HOUR, 24 * HOUR));
    }

    @Test
    void zeroDurationTurnsTheMemoryOff() {
        assertFalse(RememberRules.stillValid(1_000L, 1_000L, 0));
    }

    @Test
    void aDateInTheFutureIsNotTrusted() {
        // Horloge du serveur reculée, ou fichier retouché : on redemande le mot de passe.
        assertFalse(RememberRules.stillValid(10 * HOUR, 9 * HOUR, 24 * HOUR));
    }

    @Test
    void aMaskedAddressNeverShowsTheWholeAddress() {
        assertEquals("203.0.x.x", RememberRules.masked("203.0.113.7"));
        String v6 = RememberRules.masked("2001:db8:aaaa:bbbb:cccc:dddd:eeee:ffff");
        assertFalse(v6.contains("eeee") || v6.contains("ffff") || v6.contains("cccc") || v6.contains("bbbb"), v6);
        assertFalse(RememberRules.masked("v6:20010db8aaaabbbb").contains("aaaabbbb"));
        assertFalse(RememberRules.masked("un-nom-de-machine").contains("machine"));
    }
}
