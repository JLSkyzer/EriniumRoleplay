package fr.eriniumgroup.roleplay.auth;

import fr.eriniumgroup.roleplay.auth.logic.AttemptPolicy;
import fr.eriniumgroup.roleplay.auth.logic.AttemptPolicy.Decision;
import fr.eriniumgroup.roleplay.auth.logic.AttemptPolicy.Settings;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AttemptPolicyTest {

    private static final long MIN = 60_000L;
    private static final long HOUR = 60 * MIN;
    private static final long DAY = 24 * HOUR;

    private AtomicLong now;
    private AttemptPolicy policy;

    @BeforeEach
    void setUp() {
        now = new AtomicLong(1_000_000L);
        policy = new AttemptPolicy(now::get, Settings.defaults());
    }

    private void fail(String key, String address, int times) {
        for (int i = 0; i < times; i++) {
            policy.failure(key, address);
        }
    }

    @Test
    void defaultsMatchTheDesign() {
        Settings s = Settings.defaults();
        assertEquals(5, s.maxFailures());
        assertEquals(5 * MIN, s.baseLockMillis());
        assertEquals(20, s.ipFailuresPer10Min());
        assertEquals(2, s.maxPendingPerAddress());
        assertEquals(3, s.registrationsPerAddressPerDay());
        assertEquals(5_000, s.maxAccounts());
    }

    @Test
    void lockAfterMaxFailuresForSamePair() {
        fail("alice", "1.1.1.1", 4);
        assertTrue(policy.canTry("alice", "1.1.1.1").allowed());
        policy.failure("alice", "1.1.1.1");
        Decision locked = policy.canTry("alice", "1.1.1.1");
        assertFalse(locked.allowed());
        assertEquals(5 * MIN, locked.waitMillis());
        now.addAndGet(5 * MIN - 1);
        assertFalse(policy.canTry("alice", "1.1.1.1").allowed());
        now.addAndGet(2);
        assertTrue(policy.canTry("alice", "1.1.1.1").allowed());
    }

    @Test
    void lockDoublesAtEachLock() {
        fail("alice", "1.1.1.1", 5);
        assertEquals(5 * MIN, policy.canTry("alice", "1.1.1.1").waitMillis());
        now.addAndGet(5 * MIN + 1);
        fail("alice", "1.1.1.1", 5);
        assertEquals(10 * MIN, policy.canTry("alice", "1.1.1.1").waitMillis());
        now.addAndGet(10 * MIN + 1);
        fail("alice", "1.1.1.1", 5);
        assertEquals(20 * MIN, policy.canTry("alice", "1.1.1.1").waitMillis());
    }

    @Test
    void attackerFromOtherAddressCannotLockOwner() {
        fail("alice", "9.9.9.9", 5);
        assertFalse(policy.canTry("alice", "9.9.9.9").allowed());
        assertTrue(policy.canTry("alice", "1.1.1.1").allowed(), "le proprietaire, depuis son adresse, peut encore essayer");
    }

    @Test
    void perKeySlowdownGrowsButNeverBlocks() {
        for (int i = 0; i < 10; i++) {
            policy.failure("alice", "10.0.0." + i);
        }
        long after10 = policy.canTry("alice", "1.1.1.1").waitMillis();
        for (int i = 10; i < 30; i++) {
            policy.failure("alice", "10.0.0." + i);
        }
        long after30 = policy.canTry("alice", "1.1.1.1").waitMillis();
        for (int i = 30; i < 50; i++) {
            policy.failure("alice", "10.0.0." + i);
        }
        Decision after50 = policy.canTry("alice", "1.1.1.1");
        for (int i = 50; i < 90; i++) {
            policy.failure("alice", "10.0.0." + i);
        }
        Decision after90 = policy.canTry("alice", "1.1.1.1");

        assertTrue(after10 > 0);
        assertTrue(after30 > after10);
        assertTrue(after50.waitMillis() >= after30);
        assertTrue(after50.allowed() && after90.allowed(), "le ralentissement ne bloque jamais le proprietaire");
        assertEquals(5_000, after90.waitMillis(), "plafonne a 5 secondes");
    }

    @Test
    void ipCapBlocksAddressAfter20Failures() {
        for (int i = 0; i < 20; i++) {
            policy.failure("key" + i, "5.5.5.5");
        }
        Decision blocked = policy.canTry("fresh", "5.5.5.5");
        assertFalse(blocked.allowed());
        assertTrue(blocked.waitMillis() > 0 && blocked.waitMillis() <= 10 * MIN);
        assertTrue(policy.canTry("fresh", "6.6.6.6").allowed());
        now.addAndGet(10 * MIN + 1);
        assertTrue(policy.canTry("fresh", "5.5.5.5").allowed(), "la fenetre de 10 minutes est glissante");
    }

    @Test
    void ipCapCanBeDisabled() {
        policy = new AttemptPolicy(now::get, new Settings(5, 5 * MIN, 0, 2, 3, 5_000));
        for (int i = 0; i < 200; i++) {
            policy.failure("key" + i, "5.5.5.5");
        }
        assertTrue(policy.canTry("fresh", "5.5.5.5").allowed());
    }

    @Test
    void successResetsPairIncludingTheLockDoubling() {
        fail("alice", "1.1.1.1", 4);
        policy.success("alice", "1.1.1.1");
        fail("alice", "1.1.1.1", 4);
        assertTrue(policy.canTry("alice", "1.1.1.1").allowed(), "le compteur est reparti de zero");

        policy.failure("alice", "1.1.1.1");
        now.addAndGet(5 * MIN + 1);
        policy.success("alice", "1.1.1.1");
        fail("alice", "1.1.1.1", 5);
        assertEquals(5 * MIN, policy.canTry("alice", "1.1.1.1").waitMillis(), "le doublement est remis a zero aussi");
    }

    @Test
    void unlockClearsEveryPairOfTheKey() {
        fail("alice", "1.1.1.1", 5);
        fail("alice", "2.2.2.2", 5);
        policy.unlock("alice");
        assertTrue(policy.canTry("alice", "1.1.1.1").allowed());
        assertTrue(policy.canTry("alice", "2.2.2.2").allowed());
        fail("alice", "1.1.1.1", 5);
        assertEquals(5 * MIN, policy.canTry("alice", "1.1.1.1").waitMillis());
    }

    @Test
    void oldFailuresAreForgotten() {
        fail("alice", "1.1.1.1", 4);
        now.addAndGet(HOUR + 1);
        policy.failure("alice", "1.1.1.1");
        assertTrue(policy.canTry("alice", "1.1.1.1").allowed(), "4 echecs il y a plus d'une heure ne comptent plus");
    }

    @Test
    void pendingSessionsCappedPerAddress() {
        assertTrue(policy.allowSession("1.1.1.1", 0));
        assertTrue(policy.allowSession("1.1.1.1", 1));
        assertFalse(policy.allowSession("1.1.1.1", 2));
        assertFalse(policy.allowSession("1.1.1.1", 7));
    }

    @Test
    void registrationsCappedPerDay() {
        for (int i = 0; i < 3; i++) {
            assertTrue(policy.allowRegistration("1.1.1.1", 10));
            policy.registered("1.1.1.1");
        }
        assertFalse(policy.allowRegistration("1.1.1.1", 10));
        assertTrue(policy.allowRegistration("2.2.2.2", 10), "une autre adresse n'est pas touchee");
        now.addAndGet(DAY + 1);
        assertTrue(policy.allowRegistration("1.1.1.1", 10), "reprise le lendemain");
    }

    @Test
    void accountCountCap() {
        assertTrue(policy.allowRegistration("1.1.1.1", 4_999));
        assertFalse(policy.allowRegistration("1.1.1.1", 5_000));
    }

    @Test
    void ipv6GroupedBySlash64() {
        String a = AttemptPolicy.addressKey("2001:db8:1:2:aaaa:bbbb:cccc:dddd");
        String b = AttemptPolicy.addressKey("2001:db8:1:2::1");
        String c = AttemptPolicy.addressKey("2001:db8:1:3::1");
        assertEquals(a, b);
        assertNotEquals(a, c);
    }

    @Test
    void ipv4KeyIgnoresSlashAndPort() {
        assertEquals("1.2.3.4", AttemptPolicy.addressKey("1.2.3.4"));
        assertEquals("1.2.3.4", AttemptPolicy.addressKey("/1.2.3.4:25565"));
        assertEquals(AttemptPolicy.addressKey("2001:db8:1:2::1"), AttemptPolicy.addressKey("/[2001:db8:1:2::9]:25565"));
    }

    @Test
    void ipv6SlashedFailuresShareTheAddressCap() {
        for (int i = 0; i < 20; i++) {
            policy.failure("key" + i, "2001:db8:1:2::" + Integer.toHexString(i + 1));
        }
        assertFalse(policy.canTry("fresh", "2001:db8:1:2:ffff::1").allowed());
        assertTrue(policy.canTry("fresh", "2001:db8:1:9::1").allowed());
    }
}
