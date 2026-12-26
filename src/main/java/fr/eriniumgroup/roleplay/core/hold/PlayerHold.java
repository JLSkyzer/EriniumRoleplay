package fr.eriniumgroup.roleplay.core.hold;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/**
 * Les joueurs immobiles et intouchables : pas encore connectés, ou en train de fabriquer leur personnage. Chaque
 * fonctionnalité déclare ses raisons de retenir un joueur ; {@link HoldGuard} les applique toutes de la même façon.
 */
public final class PlayerHold {

    private static final List<Predicate<ServerPlayer>> REASONS = new CopyOnWriteArrayList<>();
    /** Les joueurs que le mod est lui-même en train de déplacer. */
    private static final Set<UUID> SUSPENDED = ConcurrentHashMap.newKeySet();

    private PlayerHold() {
    }

    public static void register(Predicate<ServerPlayer> reason) {
        REASONS.add(reason);
    }

    public static boolean isHeld(ServerPlayer player) {
        if (SUSPENDED.contains(player.getUUID())) {
            return false;
        }
        for (Predicate<ServerPlayer> reason : REASONS) {
            if (reason.test(player)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Suspend les retenues le temps de {@code action}, sur le fil serveur : un geste du mod sur un joueur retenu (changer
     * de dimension, lui rendre un objet) ne doit pas être annulé par nos propres gardes.
     */
    public static void suspend(ServerPlayer player, Runnable action) {
        boolean added = SUSPENDED.add(player.getUUID());
        try {
            action.run();
        } finally {
            if (added) {
                SUSPENDED.remove(player.getUUID());
            }
        }
    }

    /** Replace un joueur retenu là où il était : rien d'écrit chez lui, seulement sa position du moment. */
    public static void keepAt(ServerPlayer player, Vec3 anchor) {
        if (player.position().distanceToSqr(anchor) > 0.0001) {
            player.connection.teleport(anchor.x, anchor.y, anchor.z, player.getYRot(), player.getXRot());
        }
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0.0F;
    }
}
