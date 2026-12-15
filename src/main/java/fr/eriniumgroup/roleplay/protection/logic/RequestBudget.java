package fr.eriniumgroup.roleplay.protection.logic;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Au plus tant de demandes par joueur sur toute seconde glissante (20 ticks). Fil du serveur seulement. */
public final class RequestBudget {
    private static final int SECOND = 20;

    private final int limit;
    private final Map<UUID, ArrayDeque<Integer>> accepted = new HashMap<>();

    public RequestBudget(int perSecond) {
        this.limit = perSecond;
    }

    public boolean allow(UUID player, int tick) {
        ArrayDeque<Integer> ticks = accepted.computeIfAbsent(player, key -> new ArrayDeque<>());
        // Un tick « dans le futur » vient d'un compteur reparti de zéro.
        while (!ticks.isEmpty() && (ticks.peekFirst() <= tick - SECOND || ticks.peekFirst() > tick)) {
            ticks.pollFirst();
        }
        if (ticks.size() >= limit) {
            return false;
        }
        ticks.addLast(tick);
        return true;
    }

    public void forget(UUID player) {
        accepted.remove(player);
    }

    public void clear() {
        accepted.clear();
    }
}
