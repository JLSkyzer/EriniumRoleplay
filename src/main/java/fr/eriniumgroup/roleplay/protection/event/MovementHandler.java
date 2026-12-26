package fr.eriniumgroup.roleplay.protection.event;

import fr.eriniumgroup.roleplay.protection.logic.TickGuard;
import com.sk89q.worldedit.util.Location;
import com.sk89q.worldedit.world.World;
import com.sk89q.worldguard.LocalPlayer;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.config.ConfigurationManager;
import com.sk89q.worldguard.protection.ApplicableRegionSet;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import com.sk89q.worldguard.protection.regions.RegionQuery;
import com.sk89q.worldguard.session.MoveType;
import com.sk89q.worldguard.session.SessionManager;
import fr.eriniumgroup.roleplay.core.event.PlayerRelocatedEvent;
import fr.eriniumgroup.roleplay.mixin.protection.ServerGamePacketListenerAccessor;
import fr.eriniumgroup.roleplay.protection.ProtectionFeature;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeLocalPlayer;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeWorlds;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Entrées, sorties et téléportations. Forge n'annonce pas les déplacements d'un joueur : ils sont relus à la fin de
 * chaque tick, et un refus le ramène à sa dernière position permise.
 */
public final class MovementHandler {

    /** Ce qu'on a vu d'un joueur au tick précédent : un changement dit qu'il a été téléporté. */
    private record Seen(int teleports, ResourceKey<Level> dimension) {
    }

    private static final Map<UUID, Seen> SEEN = new HashMap<>();

    private MovementHandler() {
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !ProtectionFeature.isRunning()) {
            return;
        }
        for (ServerPlayer player : List.copyOf(event.getServer().getPlayerList().getPlayers())) {
            if (!(player instanceof FakePlayer) && !player.isRemoved() && !player.isDeadOrDying()
                    && !TickGuard.run("suivi de " + player.getGameProfile().getName(), () -> check(player))) {
                SEEN.remove(player.getUUID());
            }
        }
    }

    private static void check(ServerPlayer player) {
        Seen now = seen(player);
        Seen before = SEEN.put(player.getUUID(), now);
        boolean teleported = before != null && before.teleports() != now.teleports();
        // Deux positions de mondes différents peuvent avoir les mêmes coordonnées : le contrôle est alors forcé.
        boolean otherDimension = before != null && !before.dimension().equals(now.dimension());
        ConfigurationManager config = config();
        boolean asTeleport = teleported && config.usePlayerTeleports;
        if (!asTeleport && !config.usePlayerMove) {
            return;
        }
        MoveType type = asTeleport ? MoveType.TELEPORT
                : player.isFallFlying() ? MoveType.GLIDE
                : player.isSwimming() ? MoveType.SWIM
                : player.getVehicle() != null ? MoveType.RIDE
                : MoveType.MOVE;
        ForgeLocalPlayer local = ForgeLocalPlayer.of(player);
        Location back = sessions().get(local).testMoveTo(local, local.getLocation(), type, otherDimension);
        if (back != null) {
            sendBack(player, back);
            // Notre propre téléportation n'est pas un déplacement à juger au prochain tick.
            SEEN.put(player.getUUID(), seen(player));
        }
    }

    private static Seen seen(ServerPlayer player) {
        return new Seen(((ServerGamePacketListenerAccessor) player.connection).erinium$awaitingTeleport(),
                player.level().dimension());
    }

    /**
     * Ramène le joueur, et avec lui sa monture et les bêtes qu'elle porte. Les autres joueurs à bord sont seulement
     * descendus : chacun est jugé pour son compte.
     */
    private static void sendBack(ServerPlayer player, Location back) {
        ServerLevel level = ForgeWorlds.level((World) back.getExtent());
        double x = back.getBlockX() + 0.5;
        int y = back.getBlockY();
        double z = back.getBlockZ() + 0.5;
        if (player.isSleeping()) {
            player.stopSleeping();
        }
        if (!level.equals(player.level())) {
            // Sans ce délai, le portail d'où il sort le renverrait aussitôt.
            player.setPortalCooldown();
        }
        Entity vehicle = player.getVehicle();
        if (vehicle != null) {
            List<Entity> chain = new ArrayList<>();
            for (Entity current = vehicle; current != null; current = current.getVehicle()) {
                chain.add(current);
            }
            Entity root = chain.get(chain.size() - 1);
            List<Entity> followers = new ArrayList<>(chain);
            root.getIndirectPassengers().forEach(passenger -> {
                if (!(passenger instanceof ServerPlayer) && !followers.contains(passenger)) {
                    followers.add(passenger);
                }
            });
            // Descendre d'abord : le client d'un conducteur n'accepte pas qu'on déplace sa monture sous lui.
            player.stopRiding();
            chain.forEach(Entity::stopRiding);
            chain.forEach(Entity::ejectPassengers);
            for (Entity follower : followers) {
                follower.stopRiding();
                follower.setDeltaMovement(Vec3.ZERO);
                move(follower, level, x, follower instanceof LivingEntity ? y : y + 1, z);
            }
            y++;
        }
        player.teleportTo(level, x, y, z, player.getYRot(), player.getXRot());
    }

    private static void move(Entity entity, ServerLevel level, double x, double y, double z) {
        if (level.equals(entity.level())) {
            entity.teleportTo(x, y, z);
        } else {
            entity.teleportTo(level, x, y, z, java.util.Set.of(), entity.getYRot(), entity.getXRot());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onMount(EntityMountEvent event) {
        if (!ProtectionFeature.isRunning() || !config().usePlayerMove || !event.isMounting()
                || !(event.getEntityMounting() instanceof ServerPlayer player) || player instanceof FakePlayer
                || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        Entity vehicle = event.getEntityBeingMounted();
        ForgeLocalPlayer local = ForgeLocalPlayer.of(player);
        Location target = new Location(ForgeWorlds.world(level), vehicle.getX(), vehicle.getY(), vehicle.getZ());
        if (sessions().get(local).testMoveTo(local, target, MoveType.EMBARK, true) != null) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onEnderPearl(EntityTeleportEvent.EnderPearl event) {
        if (refusesJump(event.getPlayer(), event, Flags.ENDERPEARL)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onChorusFruit(EntityTeleportEvent.ChorusFruit event) {
        if (event.getEntityLiving() instanceof ServerPlayer player && refusesJump(player, event, Flags.CHORUS_TELEPORT)) {
            event.setCanceled(true);
        }
    }

    /** Perle et chorus : le flag du départ puis celui de l'arrivée, avant les règles d'entrée et de sortie. */
    private static boolean refusesJump(ServerPlayer player, EntityTeleportEvent event, StateFlag flag) {
        if (!ProtectionFeature.isRunning() || player instanceof FakePlayer || !config().usePlayerTeleports
                || !(player.level() instanceof ServerLevel level)) {
            return false;
        }
        ForgeLocalPlayer local = ForgeLocalPlayer.of(player);
        World world = ForgeWorlds.world(level);
        Location to = new Location(world, event.getTargetX(), event.getTargetY(), event.getTargetZ());
        if (!sessions().hasBypass(local, world)) {
            RegionQuery query = WorldGuard.getInstance().getPlatform().getRegionContainer().createQuery();
            ApplicableRegionSet from = query.getApplicableRegions(local.getLocation());
            ApplicableRegionSet target = query.getApplicableRegions(to);
            if (!from.testState(local, flag)) {
                tell(local, from.queryValue(local, Flags.EXIT_DENY_MESSAGE));
                return true;
            }
            if (!target.testState(local, flag)) {
                tell(local, target.queryValue(local, Flags.ENTRY_DENY_MESSAGE));
                return true;
            }
        }
        return sessions().get(local).testMoveTo(local, to, MoveType.TELEPORT) != null;
    }

    private static void tell(LocalPlayer player, @Nullable String message) {
        if (message != null && !message.isEmpty()) {
            player.printRaw(message);
        }
    }

    /** Le flag {@code spawn} de la région où le joueur est mort décide du lieu de sa réapparition. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!ProtectionFeature.isRunning() || !(event.getEntity() instanceof ServerPlayer player)
                || player instanceof FakePlayer) {
            return;
        }
        ForgeLocalPlayer local = ForgeLocalPlayer.of(player);
        GlobalPos death = player.getLastDeathLocation().orElse(null);
        // Revenir de l'End n'est pas une mort.
        if (!event.isEndConquered() && death != null) {
            ServerLevel level = player.server.getLevel(death.dimension());
            if (level != null) {
                Location at = new Location(ForgeWorlds.world(level), death.pos().getX() + 0.5, death.pos().getY(),
                        death.pos().getZ() + 0.5);
                Location spawn = WorldGuard.getInstance().getPlatform().getRegionContainer().createQuery()
                        .getApplicableRegions(at).queryValue(local, Flags.SPAWN_LOC);
                if (spawn != null) {
                    player.teleportTo(ForgeWorlds.level((World) spawn.getExtent()), spawn.getX(), spawn.getY(),
                            spawn.getZ(), spawn.getYaw(), spawn.getPitch());
                    // Pendant cet événement la connexion désigne encore l'ancien joueur : elle prévient le client,
                    // mais c'est le nouveau qu'il faut placer.
                    player.moveTo(spawn.getX(), spawn.getY(), spawn.getZ(), spawn.getYaw(), spawn.getPitch());
                }
            }
        }
        if (config().usePlayerMove) {
            sessions().get(local).testMoveTo(local, local.getLocation(), MoveType.RESPAWN, true);
            SEEN.put(player.getUUID(), seen(player));
        }
    }

    /** Placé ailleurs par le mod (autre personnage) : on repart de là, les règles d'entrée et de sortie ne jouent pas. */
    @SubscribeEvent
    public static void onRelocated(PlayerRelocatedEvent event) {
        if (ProtectionFeature.isRunning() && event.getEntity() instanceof ServerPlayer player
                && !(player instanceof FakePlayer)) {
            sessions().resetState(ForgeLocalPlayer.of(player));
            SEEN.put(player.getUUID(), seen(player));
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        SEEN.remove(event.getEntity().getUUID());
    }

    private static ConfigurationManager config() {
        return WorldGuard.getInstance().getPlatform().getGlobalStateManager();
    }

    private static SessionManager sessions() {
        return WorldGuard.getInstance().getPlatform().getSessionManager();
    }
}
