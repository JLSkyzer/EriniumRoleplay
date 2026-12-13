package fr.eriniumgroup.roleplay.protection.logic;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;

/** Un suivi par tick qui lève une exception arrêterait le serveur, et de nouveau à chaque redémarrage. */
public final class TickGuard {

    private static final Logger LOG = LoggerFactory.getLogger(TickGuard.class);
    /** Une ligne par minute et par suivi : le même défaut revient vingt fois par seconde. */
    private static final long QUIET_MILLIS = 60_000;
    /** Fil du serveur seulement. */
    private static final Map<String, Long> SILENT_UNTIL = new HashMap<>();

    private TickGuard() {
    }

    /** @return {@code false} si la tâche a échoué ; l'erreur est journalisée. */
    public static boolean run(String what, Runnable task) {
        try {
            task.run();
            return true;
        } catch (RuntimeException e) {
            long now = System.currentTimeMillis();
            if (now >= SILENT_UNTIL.getOrDefault(what, 0L)) {
                SILENT_UNTIL.put(what, now + QUIET_MILLIS);
                LOG.error("Protection des zones : {} a échoué", what, e);
            }
            return false;
        }
    }
}
