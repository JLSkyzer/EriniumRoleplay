package fr.eriniumgroup.roleplay.protection.event;

import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.session.AbstractSessionManager;
import fr.eriniumgroup.roleplay.protection.ProtectionFeature;
import fr.eriniumgroup.roleplay.protection.platform.ForgeSessionManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/** La vie des sessions : connexion, une fois par seconde, déconnexion. */
public final class SessionHandler {

    private SessionHandler() {
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (ProtectionFeature.isRunning() && event.getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer)) {
            sessions().login(player);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (ProtectionFeature.isRunning() && event.getEntity() instanceof ServerPlayer player) {
            sessions().logout(player);
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && ProtectionFeature.isRunning()
                && event.getServer().getTickCount() % AbstractSessionManager.RUN_DELAY == 0) {
            sessions().tickPlayers();
        }
    }

    private static ForgeSessionManager sessions() {
        return (ForgeSessionManager) WorldGuard.getInstance().getPlatform().getSessionManager();
    }
}
