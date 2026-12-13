package fr.eriniumgroup.roleplay.protection.platform;

import fr.eriniumgroup.roleplay.protection.logic.TickGuard;
import com.sk89q.worldedit.util.Location;
import com.sk89q.worldedit.world.World;
import com.sk89q.worldedit.world.weather.WeatherType;
import com.sk89q.worldguard.LocalPlayer;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.session.AbstractSessionManager;
import com.sk89q.worldguard.session.MoveType;
import com.sk89q.worldguard.session.Session;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeLocalPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Les sessions des joueurs : ouvertes à la connexion, avancées chaque seconde, fermées à la déconnexion. La météo et
 * l'heure qu'une région impose sont gardées par identifiant : le {@link ServerPlayer} change à la réapparition.
 */
public final class ForgeSessionManager extends AbstractSessionManager {

    /** Une heure imposée : absolue, ou décalage par rapport à celle du monde. */
    public record TimeOverride(long time, boolean relative) {
    }

    private final MinecraftServer server;
    private final Map<UUID, WeatherType> weather = new HashMap<>();
    private final Map<UUID, TimeOverride> times = new HashMap<>();

    ForgeSessionManager(MinecraftServer server) {
        this.server = server;
    }

    /**
     * Le plugin ouvre la session à la connexion ; sans elle, les opérateurs ne contourneraient rien. Le joueur fictif d'un
     * mod n'en reçoit pas : il subirait le mode de jeu, les soins et les messages. Sa permission suffit.
     */
    @Override
    public boolean hasBypass(LocalPlayer player, World world) {
        if (player instanceof ForgeLocalPlayer local && local.handle() instanceof FakePlayer) {
            return player.hasPermission("worldguard.region.bypass." + WorldGuard.worldKey(world));
        }
        get(player);
        return super.hasBypass(player, world);
    }

    @Override
    public void resetAllStates() {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            resetState(ForgeLocalPlayer.of(player));
        }
    }

    public void login(ServerPlayer player) {
        LocalPlayer local = ForgeLocalPlayer.of(player);
        if (getIfPresent(local) == null) {
            get(local);
        } else {
            resetState(local);
        }
    }

    /** Appelé une fois par seconde. */
    public void tickPlayers() {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            TickGuard.run("session de " + player.getGameProfile().getName(), () -> {
                ForgeLocalPlayer local = ForgeLocalPlayer.of(player);
                get(local).tick(local);
                // Le serveur vient de resynchroniser l'heure et la météo de tous : celles d'une région repassent derrière.
                local.sendAmbience();
            });
        }
    }

    public void logout(ServerPlayer player) {
        ForgeLocalPlayer local = ForgeLocalPlayer.of(player);
        Session session = getIfPresent(local);
        if (session != null) {
            // Le dernier pas avant de partir n'a pas encore été jugé.
            Location back = WorldGuard.getInstance().getPlatform().getGlobalStateManager().usePlayerMove
                    ? session.testMoveTo(local, local.getLocation(), MoveType.OTHER_CANCELLABLE) : null;
            if (back != null && back.getExtent().equals(local.getWorld())) {
                player.teleportTo(back.getBlockX() + 0.5, back.getBlockY(), back.getBlockZ() + 0.5);
            }
            session.uninitialize(local);
        }
        weather.remove(player.getUUID());
        times.remove(player.getUUID());
    }

    /** À l'arrêt, avant que les régions soient déchargées. */
    public void shutdown() {
        server.getPlayerList().getPlayers().forEach(this::logout);
    }

    @Nullable
    public WeatherType weatherOf(UUID player) {
        return weather.get(player);
    }

    public void setWeather(UUID player, @Nullable WeatherType type) {
        if (type == null) {
            weather.remove(player);
        } else {
            weather.put(player, type);
        }
    }

    @Nullable
    public TimeOverride timeOf(UUID player) {
        return times.get(player);
    }

    public void setTime(UUID player, @Nullable TimeOverride override) {
        if (override == null) {
            times.remove(player);
        } else {
            times.put(player, override);
        }
    }
}
