package fr.eriniumgroup.roleplay.protection.logic;

import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import com.sk89q.worldguard.session.Session;
import fr.eriniumgroup.roleplay.protection.ProtectionFeature;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeLocalPlayer;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeWorlds;
import fr.eriniumgroup.roleplay.protection.platform.ForgeWorldConfiguration;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.util.FakePlayer;

/** Ce que les flags décident pour le corps d'un joueur : invincibilité, faim, régénération. */
public final class PlayerStateRules {

    private PlayerStateRules() {
    }

    /** Sans session (joueur fictif, protection arrêtée), personne n'est invincible. */
    public static boolean isInvincible(ServerPlayer player) {
        if (!applies(player)) {
            return false;
        }
        ForgeLocalPlayer local = ForgeLocalPlayer.of(player);
        Session session = WorldGuard.getInstance().getPlatform().getSessionManager().getIfPresent(local);
        return session != null && session.isInvincible(local);
    }

    /** Le flag est-il posé à {@code deny} là où se tient le joueur ? Sans contournement, comme dans le plugin. */
    public static boolean refuses(ServerPlayer player, StateFlag flag) {
        if (!applies(player)) {
            return false;
        }
        ForgeLocalPlayer local = ForgeLocalPlayer.of(player);
        return !WorldGuard.getInstance().getPlatform().getRegionContainer().createQuery()
                .testState(local.getLocation(), local, flag);
    }

    /** La vie rendue par la nourriture ou le mode paisible ; les potions ne sont pas concernées. */
    public static boolean refusesRegen(Player player) {
        if (!(player instanceof ServerPlayer server) || !applies(server)) {
            return false;
        }
        ForgeWorldConfiguration config = (ForgeWorldConfiguration) WorldGuard.getInstance().getPlatform()
                .getGlobalStateManager().get(ForgeWorlds.world(server.serverLevel()));
        return config.disableHealthRegain || refuses(server, Flags.HEALTH_REGEN);
    }

    /** La barre de faim ne doit pas baisser : joueur invincible, ou {@code natural-hunger-drain deny}. */
    public static boolean keepsFood(Player player) {
        return player instanceof ServerPlayer server && (isInvincible(server) || refuses(server, Flags.HUNGER_DRAIN));
    }

    private static boolean applies(ServerPlayer player) {
        return ProtectionFeature.isRunning() && !(player instanceof FakePlayer);
    }
}
