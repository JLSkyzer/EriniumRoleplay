package fr.eriniumgroup.roleplay.protection.adapter;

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
import net.minecraft.server.players.UserBanListEntry;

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

    @Override
    public boolean hasPermission(String node) {
        if (node.startsWith("worldguard.")) {
            return Permissions.has(handle.hasPermissions(Permissions.ADMIN_LEVEL) ? Permissions.ADMIN_LEVEL : 0, node);
        }
        return super.hasPermission(node);
    }

    @Override
    public boolean hasGroup(String group) {
        return false; // Pas encore de rangs.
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

    @Override
    public void setHealth(double health) {
        handle.setHealth((float) health);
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

    // Meteo et heure propres a un joueur : les flags time-lock et weather-lock viennent avec la seconde partie du plan.

    @Override
    public WeatherType getPlayerWeather() {
        return null;
    }

    @Override
    public void setPlayerWeather(WeatherType weather) {
        sendWeather(weather);
    }

    @Override
    public void resetPlayerWeather() {
        sendWeather(handle.serverLevel().isRaining() ? WeatherTypes.RAIN : WeatherTypes.CLEAR);
    }

    private void sendWeather(WeatherType weather) {
        boolean clear = weather == WeatherTypes.CLEAR;
        handle.connection.send(new ClientboundGameEventPacket(
                clear ? ClientboundGameEventPacket.STOP_RAINING : ClientboundGameEventPacket.START_RAINING, 0));
    }

    @Override
    public boolean isPlayerTimeRelative() {
        return false;
    }

    @Override
    public long getPlayerTimeOffset() {
        return 0;
    }

    @Override
    public void setPlayerTime(long time, boolean relative) {
        // Seconde partie du plan (flag time-lock).
    }

    @Override
    public void resetPlayerTime() {
        // Seconde partie du plan (flag time-lock).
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
        handle.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(subtitle == null ? "" : subtitle)));
        handle.connection.send(new ClientboundSetTitleTextPacket(Component.literal(title == null ? "" : title)));
    }

    @Override
    public void resetFallDistance() {
        handle.resetFallDistance();
    }

    @Override
    public void teleport(Location location, String successMessage, String failMessage) {
        if (location.getExtent() instanceof World world) {
            handle.teleportTo(ForgeAdapter.adapt(world), location.getX(), location.getY(), location.getZ(),
                    location.getYaw(), location.getPitch());
            print(successMessage);
        } else {
            printError(failMessage);
        }
    }
}
