package fr.eriniumgroup.roleplay.protection;

import fr.eriniumgroup.roleplay.protection.logic.TickGuard;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Le suivi d'un joueur qui plante ne doit pas arrêter le serveur. */
class TickGuardTest {

    @Test
    void aFailingTaskIsReportedNotThrown() {
        assertDoesNotThrow(() -> assertFalse(TickGuard.run("essai", () -> {
            throw new IllegalStateException("monde decharge");
        })));
    }

    @Test
    void aTaskThatSucceedsRunsOnce() {
        AtomicInteger runs = new AtomicInteger();
        assertTrue(TickGuard.run("essai", runs::incrementAndGet));
        assertEquals(1, runs.get());
    }
}
