package fr.eriniumgroup.roleplay.protection;

import fr.eriniumgroup.roleplay.protection.logic.JulBridge;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** WorldGuard journalise avec java.util.logging, que Forge n'ecrit pas dans latest.log : un relais est necessaire. */
class JulBridgeTest {

    @Test
    void childLoggerMessagesReachTheSinkOnceWithTheirCause() {
        List<String> received = new ArrayList<>();
        JulBridge.install("test.bridge", (level, message, cause) ->
                received.add(level + " " + message + " " + (cause == null ? "-" : cause.getMessage())));
        JulBridge.install("test.bridge", (level, message, cause) ->
                received.add(level + " " + message + " " + (cause == null ? "-" : cause.getMessage())));

        Logger.getLogger("test.bridge.storage").log(Level.WARNING, "lecture impossible", new IllegalStateException("yaml"));

        assertEquals(List.of("WARNING lecture impossible yaml"), received);
    }
}
