package fr.eriniumgroup.roleplay.protection.adapter;

import com.sk89q.worldedit.world.gamemode.GameMode;
import com.sk89q.worldedit.world.gamemode.GameModes;
import com.sk89q.worldguard.WorldGuard;
import fr.eriniumgroup.roleplay.protection.platform.ForgeSessionManager;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import com.sk89q.worldedit.forge.ForgeAdapter;
import com.sk89q.worldedit.forge.ForgePlayer;
import com.sk89q.worldedit.util.Location;
import com.sk89q.worldedit.world.World;
import com.sk89q.worldedit.world.weather.WeatherType;
import com.sk89q.worldedit.world.weather.WeatherTypes;
import com.sk89q.worldguard.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.network.protocol.game.ClientboundSetDefaultSpawnPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.server.level.ServerPlayer;
import fr.eriniumgroup.roleplay.core.rights.Rights;
import fr.eriniumgroup.roleplay.protection.logic.DenyMessages;
import net.minecraft.server.players.UserBanListEntry;

import java.util.Locale;

/** Un joueur Forge tel que WorldGuard le voit. Objet jetable : l'etat durable reste sur le {@link ServerPlayer}. */
public final class ForgeLocalPlayer extends ForgePlayer implements LocalPlayer {

    private final ServerPlayer handle;

    private ForgeLocalPlayer(ServerPlayer handle) {
        super(handle);
        this.handle = handle;
    }

    public static ForgeLocalPlayer of(ServerPlayer player) {
        return new ForgeLocalPlayer(player);
    }

    public ServerPlayer handle() {
        return handle;
    }

    /** Un message déjà construit, que le client traduit. */
    public void send(Component message) {
        handle.sendSystemMessage(message);
    }

    /** Les messages d'entrée et de sortie par défaut passent par ici : leur valeur est une clé. */
    @Override
    public void printRaw(String msg) {
        Component standard = DenyMessages.standard(msg, null);
        if (standard != null) {
            send(standard);
        } else {
            super.printRaw(msg);
        }
    }

    @Override
    public boolean hasPermission(String node) {
        if (node.startsWith("worldguard.")) {
            int level = handle.hasPermissions(Permissions.ADMIN_LEVEL) ? Permissions.ADMIN_LEVEL : 0;
            return Rights.has(handle, node, Permissions.has(level, node));
        }
        return super.hasPermission(node);
    }

    @Override
    public boolean hasGroup(String group) {
        return Rights.groups(handle).contains(group.toLowerCase(Locale.ROOT));
    }

    @Override
    public String[] getGroups() {
        return Rights.groups(handle).toArray(String[]::new);
    }

    @Override
    public void kick(String msg) {
        handle.connection.disconnect(Component.literal(msg));
    }

    @Override
    public void ban(String msg) {
        handle.server.getPlayerList().getBans()
                .add(new UserBanListEntry(handle.getGameProfile(), null, "WorldGuard", null, msg));
        kick(msg);
    }

    @Override
    public double getHealth() {
        return handle.getHealth();
    }

    /** {@code setHealth(0)} de Forge viderait la barre sans tuer : ni message ni butin. */
    @Override
    public void setHealth(double health) {
        if (health <= 0) {
            handle.kill();
        } else {
            handle.setHealth((float) health);
        }
    }

    @Override
    public GameMode getGameMode() {
        return GameModes.get(handle.gameMode.getGameModeForPlayer().getName());
    }

    @Override
    public void setGameMode(GameMode mode) {
        handle.setGameMode(GameType.byName(mode.getId()));
    }

    @Override
    public double getMaxHealth() {
        return handle.getMaxHealth();
    }

    @Override
    public double getFoodLevel() {
        return handle.getFoodData().getFoodLevel();
    }

    @Override
    public void setFoodLevel(double foodLevel) {
        handle.getFoodData().setFoodLevel((int) foodLevel);
    }

    @Override
    public double getSaturation() {
        return handle.getFoodData().getSaturationLevel();
    }

    @Override
    public void setSaturation(double saturation) {
        handle.getFoodData().setSaturation((float) saturation);
    }

    @Override
    public float getExhaustion() {
        return handle.getFoodData().getExhaustionLevel();
    }

    @Override
    public void setExhaustion(float exhaustion) {
        handle.getFoodData().setExhaustion(exhaustion);
    }

    // Météo et heure propres à un joueur : gardées par le gestionnaire de sessions.

    @Override
    public WeatherType getPlayerWeather() {
        return sessions().weatherOf(handle.getUUID());
    }

    @Override
    public void setPlayerWeather(WeatherType weather) {
        sessions().setWeather(handle.getUUID(), weather);
        sendWeather(weather);
    }

    @Override
    public void resetPlayerWeather() {
        sessions().setWeather(handle.getUUID(), null);
        ServerLevel level = handle.serverLevel();
        sendWeather(level.isThundering() ? WeatherTypes.THUNDER_STORM : level.isRaining() ? WeatherTypes.RAIN : WeatherTypes.CLEAR);
    }

    /** Côté client, {@code START_RAINING} remet le niveau de pluie à zéro : les niveaux doivent suivre. */
    private void sendWeather(WeatherType weather) {
        boolean clear = weather == WeatherTypes.CLEAR;
        send(clear ? ClientboundGameEventPacket.STOP_RAINING : ClientboundGameEventPacket.START_RAINING, 0.0F);
        send(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, clear ? 0.0F : 1.0F);
        send(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, weather == WeatherTypes.THUNDER_STORM ? 1.0F : 0.0F);
    }

    private void send(ClientboundGameEventPacket.Type type, float value) {
        handle.connection.send(new ClientboundGameEventPacket(type, value));
    }

    /** Vrai tant que rien n'est imposé : sinon quitter une région figerait le joueur à l'aube. */
    @Override
    public boolean isPlayerTimeRelative() {
        ForgeSessionManager.TimeOverride override = sessions().timeOf(handle.getUUID());
        return override == null || override.relative();
    }

    @Override
    public long getPlayerTimeOffset() {
        ForgeSessionManager.TimeOverride override = sessions().timeOf(handle.getUUID());
        return override == null ? 0 : override.time();
    }

    @Override
    public void setPlayerTime(long time, boolean relative) {
        if (relative && time == 0) {
            resetPlayerTime();
            return;
        }
        sessions().setTime(handle.getUUID(), new ForgeSessionManager.TimeOverride(time, relative));
        sendTime();
    }

    @Override
    public void resetPlayerTime() {
        sessions().setTime(handle.getUUID(), null);
        sendTime();
    }

    /** Renvoie ce qu'une région impose, s'il y a quelque chose : le serveur l'écrase à chaque synchronisation. */
    public void sendAmbience() {
        if (sessions().timeOf(handle.getUUID()) != null) {
            sendTime();
        }
        WeatherType weather = getPlayerWeather();
        if (weather != null) {
            sendWeather(weather);
        }
    }

    private void sendTime() {
        ServerLevel level = handle.serverLevel();
        ForgeSessionManager.TimeOverride override = sessions().timeOf(handle.getUUID());
        boolean cycle = level.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT);
        long day = level.getDayTime();
        if (override != null && override.relative()) {
            day += override.time();
        } else if (override != null) {
            day = override.time();
            cycle = false;
        }
        handle.connection.send(new ClientboundSetTimePacket(level.getGameTime(), day, cycle));
    }

    private static ForgeSessionManager sessions() {
        return (ForgeSessionManager) WorldGuard.getInstance().getPlatform().getSessionManager();
    }

    @Override
    public int getFireTicks() {
        return handle.getRemainingFireTicks();
    }

    @Override
    public void setFireTicks(int fireTicks) {
        handle.setRemainingFireTicks(fireTicks);
    }

    @Override
    public void setCompassTarget(Location location) {
        handle.connection.send(new ClientboundSetDefaultSpawnPositionPacket(
                BlockPos.containing(location.getX(), location.getY(), location.getZ()), 0));
    }

    @Override
    public void sendTitle(String title, String subtitle) {
        if (WorldGuard.getInstance().getPlatform().getGlobalStateManager().get(getWorld()).forceDefaultTitleTimes) {
            handle.connection.send(new ClientboundSetTitlesAnimationPacket(10, 70, 20));
        }
        handle.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(subtitle == null ? "" : subtitle)));
        handle.connection.send(new ClientboundSetTitleTextPacket(Component.literal(title == null ? "" : title)));
    }

    @Override
    public void resetFallDistance() {
        handle.resetFallDistance();
    }

    @Override
    public boolean teleport(Location location) {
        if (location.getExtent() instanceof World world) {
            handle.teleportTo(ForgeAdapter.adapt(world), location.getX(), location.getY(), location.getZ(),
                    location.getYaw(), location.getPitch());
            return true;
        }
        return false;
    }
}
