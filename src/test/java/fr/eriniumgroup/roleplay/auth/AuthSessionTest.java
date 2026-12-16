package fr.eriniumgroup.roleplay.auth;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthSessionTest {

    @Test
    void aSessionCanOnlySendASetNumberOfRequests() {
        AuthSession session = new AuthSession(UUID.randomUUID(), "Alice", "1.1.1.1");
        for (int i = 0; i < AuthSession.MAX_REQUESTS; i++) {
            assertTrue(session.allowRequest(), "demande " + (i + 1) + " refusée trop tôt");
        }
        assertFalse(session.allowRequest(), "la demande au-delà de la limite doit être refusée");
    }
}
