package fr.eriniumgroup.roleplay.protection.logic;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

/**
 * Relais des journaux {@code java.util.logging} (ceux de WorldGuard) vers le journal du serveur. Sans lui, un fichier de
 * regions illisible n'apparait que sur la console, pas dans {@code latest.log}.
 */
public final class JulBridge {

    /** Destination des messages. */
    @FunctionalInterface
    public interface Sink {
        void accept(Level level, String message, Throwable cause);
    }

    /** Les loggers sont gardes : java.util.logging les oublie sinon, avec leurs relais. */
    private static final Map<String, Logger> INSTALLED = new ConcurrentHashMap<>();

    private JulBridge() {
    }

    /** Sans effet si le relais est deja pose sur ce logger. */
    public static void install(String loggerName, Sink sink) {
        INSTALLED.computeIfAbsent(loggerName, name -> {
            Logger logger = Logger.getLogger(name);
            logger.setUseParentHandlers(false);
            logger.addHandler(new Handler() {
                @Override
                public void publish(LogRecord record) {
                    sink.accept(record.getLevel(), record.getMessage(), record.getThrown());
                }

                @Override
                public void flush() {
                }

                @Override
                public void close() {
                }
            });
            return logger;
        });
    }
}
