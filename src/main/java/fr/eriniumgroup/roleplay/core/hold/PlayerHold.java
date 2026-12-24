package fr.eriniumgroup.roleplay.core.hold;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/**
 * Les joueurs immobiles et intouchables : pas encore connectés, ou en train de fabriquer leur personnage. Chaque
 * fonctionnalité déclare ses raisons de retenir un joueur ; {@link HoldGuard} les applique toutes de la même façon.
 */
public final class PlayerHold {

    private static final List<Predicate<ServerPlayer>> REASONS = new CopyOnWriteArrayList<>();

    private PlayerHold() {
    }

    public static void register(Predicate<ServerPlayer> reason) {
        REASONS.add(reason);
    }

    public static boolean isHeld(ServerPlayer player) {
        for (Predicate<ServerPlayer> reason : REASONS) {
            if (reason.test(player)) {
                return true;
            }
        }
        return false;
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
