package fr.eriniumgroup.roleplay.protection;

import fr.eriniumgroup.roleplay.protection.logic.RequestBudget;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La limite de demandes par joueur. */
class RequestBudgetTest {

    @Test
    void allowsTenPerSecondOverAnySlidingSecond() {
        RequestBudget budget = new RequestBudget(10);
        UUID player = new UUID(0, 1);
        // Répartis sur la fin d'une seconde : la seconde suivante ne doit pas les oublier d'un coup.
        for (int i = 0; i < 10; i++) {
            assertTrue(budget.allow(player, 10 + i), "demande " + i);
        }
        assertFalse(budget.allow(player, 20));
        assertFalse(budget.allow(player, 29));
        assertTrue(budget.allow(player, 30));
        assertFalse(budget.allow(player, 30));
        assertTrue(budget.allow(new UUID(0, 2), 30), "un autre joueur n'est pas touché");
    }

    @Test
    void refusedRequestsDoNotExtendThePenalty() {
        RequestBudget budget = new RequestBudget(2);
        UUID player = new UUID(0, 1);
        assertTrue(budget.allow(player, 0));
        assertTrue(budget.allow(player, 0));
        for (int tick = 1; tick < 20; tick++) {
            assertFalse(budget.allow(player, tick));
        }
        assertTrue(budget.allow(player, 20));
    }

    @Test
    void forgetsPlayersAndSurvivesARestartedClock() {
        RequestBudget budget = new RequestBudget(1);
        UUID player = new UUID(0, 1);
        assertTrue(budget.allow(player, 5000));
        budget.forget(player);
        assertTrue(budget.allow(player, 5000));
        // Le compteur de ticks repart de zéro quand le serveur redémarre.
        assertTrue(budget.allow(player, 3));
    }
}
