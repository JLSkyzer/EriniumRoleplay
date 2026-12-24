package fr.eriniumgroup.roleplay.character.client;

import fr.eriniumgroup.roleplay.character.appearance.Appearance;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** De quoi ont l'air les joueurs connectés, d'après le serveur. */
public final class AppearanceStore {

    private static final Map<UUID, Appearance> APPEARANCES = new ConcurrentHashMap<>();

    private AppearanceStore() {
    }

    @Nullable
    public static Appearance of(UUID player) {
        return APPEARANCES.get(player);
    }

    public static void put(UUID player, @Nullable Appearance appearance) {
        if (appearance == null) {
            APPEARANCES.remove(player);
        } else {
            APPEARANCES.put(player, appearance);
        }
    }

    public static void clear() {
        APPEARANCES.clear();
    }
}
