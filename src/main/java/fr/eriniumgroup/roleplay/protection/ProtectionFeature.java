package fr.eriniumgroup.roleplay.protection;

import com.mojang.authlib.GameProfile;
import com.sk89q.worldedit.util.Location;
import com.sk89q.worldedit.world.entity.EntityType;
import com.sk89q.worldedit.world.entity.EntityTypes;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.ApplicableRegionSet;
import com.sk89q.worldguard.protection.association.RegionAssociable;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import com.sk89q.worldguard.protection.managers.RegionManager;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeWorlds;
import fr.eriniumgroup.roleplay.protection.command.RegionCommandBridge;
import fr.eriniumgroup.roleplay.protection.event.BuildProtectionHandler;
import fr.eriniumgroup.roleplay.protection.event.ChatHandler;
import fr.eriniumgroup.roleplay.protection.event.EntityProtectionHandler;
import fr.eriniumgroup.roleplay.protection.event.DispenserProtectionHandler;
import fr.eriniumgroup.roleplay.protection.event.ExplosionProtectionHandler;
import fr.eriniumgroup.roleplay.protection.event.MovementHandler;
import fr.eriniumgroup.roleplay.protection.event.PlayerStateHandler;
import fr.eriniumgroup.roleplay.protection.event.RegionViewHandler;
import fr.eriniumgroup.roleplay.protection.event.SessionHandler;
import fr.eriniumgroup.roleplay.protection.event.SpawnProtectionHandler;
import fr.eriniumgroup.roleplay.protection.event.WorldProtectionHandler;
import fr.eriniumgroup.roleplay.protection.logic.JulBridge;
import fr.eriniumgroup.roleplay.protection.network.ProtectionPackets;
import fr.eriniumgroup.roleplay.protection.page.RegionPageHandler;
import fr.eriniumgroup.roleplay.protection.platform.ForgePlatform;
import fr.eriniumgroup.roleplay.protection.platform.ForgeSessionManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.ForgeRegistries;
import org.enginehub.squirrelid.Profile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.annotation.Nullable;
import java.util.Set;
import java.util.logging.Level;

/** Protection des zones (WorldGuard pour Forge) : branchement et cycle de vie avec le serveur. */
public final class ProtectionFeature {

    /** Non nul entre le demarrage et l'arret d'un serveur. */
    @Nullable
    private static ForgePlatform platform;

    private ProtectionFeature() {
    }

    public static void register(IEventBus modBus) {
        bridgeWorldGuardLogs();
        ProtectionPackets.register();
        MinecraftForge.EVENT_BUS.register(RegionViewHandler.class);
        MinecraftForge.EVENT_BUS.register(RegionPageHandler.class);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, ProtectionFeature::onServerStarted);
        MinecraftForge.EVENT_BUS.register(WorldProtectionHandler.class);
        MinecraftForge.EVENT_BUS.register(SpawnProtectionHandler.class);
        MinecraftForge.EVENT_BUS.register(SessionHandler.class);
        MinecraftForge.EVENT_BUS.register(MovementHandler.class);
        MinecraftForge.EVENT_BUS.register(PlayerStateHandler.class);
        MinecraftForge.EVENT_BUS.register(ChatHandler.class);
        MinecraftForge.EVENT_BUS.register(DispenserProtectionHandler.class);
        MinecraftForge.EVENT_BUS.addListener(ProtectionFeature::onServerStopping);
        MinecraftForge.EVENT_BUS.addListener(ProtectionFeature::onLevelLoad);
        MinecraftForge.EVENT_BUS.addListener(ProtectionFeature::onLevelUnload);
        MinecraftForge.EVENT_BUS.addListener(ProtectionFeature::onServerTick);
        MinecraftForge.EVENT_BUS.addListener(ProtectionFeature::onPlayerLoggedIn);
        MinecraftForge.EVENT_BUS.addListener(ProtectionFeature::onRegisterCommands);
        MinecraftForge.EVENT_BUS.register(BuildProtectionHandler.class);
        MinecraftForge.EVENT_BUS.register(EntityProtectionHandler.class);
        MinecraftForge.EVENT_BUS.register(ExplosionProtectionHandler.class);
    }

    private static void bridgeWorldGuardLogs() {
        Logger logger = LoggerFactory.getLogger("WorldGuard");
        JulBridge.install("com.sk89q.worldguard", (level, message, cause) -> {
            if (level.intValue() >= Level.SEVERE.intValue()) {
                logger.error(message, cause);
            } else if (level.intValue() >= Level.WARNING.intValue()) {
                logger.warn(message, cause);
            } else if (level.intValue() >= Level.INFO.intValue()) {
                logger.info(message, cause);
            }
        });
    }

    /** Vrai entre le demarrage et l'arret d'un serveur ; en dehors, rien n'est protege. */
    public static boolean isRunning() {
        return platform != null;
    }

    @Nullable
    public static RegionManager regions(ServerLevel level) {
        return platform == null ? null : platform.getRegionContainer().get(ForgeWorlds.world(level));
    }

    /**
     * Après WorldEdit (priorité LOWEST), qui ne remplit ses registres qu'à cet événement : lire les régions plus tôt
     * viderait les flags qui listent des entités ({@code deny-spawn}), puis réécrirait le fichier sans elles.
     */
    private static void onServerStarted(ServerStartedEvent event) {
        platform = new ForgePlatform(event.getServer());
        WorldGuard.getInstance().setPlatform(platform);
        WorldGuard.getInstance().setup();
    }

    private static void onServerStopping(ServerStoppingEvent event) {
        if (platform != null) {
            // Avant de décharger les régions : chaque joueur retrouve son mode de jeu.
            ((ForgeSessionManager) platform.getSessionManager()).shutdown();
            WorldGuard.getInstance().disable();
            platform = null;
        }
    }

    private static void onLevelLoad(LevelEvent.Load event) {
        if (platform != null && event.getLevel() instanceof ServerLevel level) {
            platform.forgeRegions().loadLevel(level);
        }
    }

    private static void onLevelUnload(LevelEvent.Unload event) {
        if (platform != null && event.getLevel() instanceof ServerLevel level) {
            platform.forgeRegions().unloadLevel(level);
        }
    }

    /** Les flags {@code mob-spawning} et {@code deny-spawn} à l'endroit où la créature apparaît. */
    public static boolean refusesSpawn(ServerLevel level, Mob mob) {
        if (platform == null || !platform.getGlobalStateManager().useRegionsCreatureSpawnEvent) {
            return false;
        }
        Location location = new Location(ForgeWorlds.world(level), mob.getX(), mob.getY(), mob.getZ());
        ApplicableRegionSet regions = platform.getRegionContainer().createQuery().getApplicableRegions(location);
        if (regions.queryState((RegionAssociable) null, Flags.MOB_SPAWNING) == StateFlag.State.DENY) {
            return true;
        }
        Set<EntityType> denied = regions.queryValue((RegionAssociable) null, Flags.DENY_SPAWN);
        return denied != null
                && denied.contains(EntityTypes.get(String.valueOf(ForgeRegistries.ENTITY_TYPES.getKey(mob.getType()))));
    }

    /** Fait connaitre le nom d'un joueur aux commandes et aux affichages de regions. */
    public static void rememberPlayer(GameProfile profile) {
        if (platform != null) {
            platform.profiles().remember(profile.getId(), profile.getName());
            WorldGuard.getInstance().getProfileCache().put(new Profile(profile.getId(), profile.getName()));
        }
    }

    private static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            rememberPlayer(player.getGameProfile());
        }
    }

    private static void onRegisterCommands(RegisterCommandsEvent event) {
        RegionCommandBridge.register(event.getDispatcher());
    }

    private static void onServerTick(TickEvent.ServerTickEvent event) {
        if (platform != null && event.phase == TickEvent.Phase.END) {
            platform.forgeRegions().tick();
        }
    }
}
