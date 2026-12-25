package fr.eriniumgroup.roleplay.protection.platform;

import com.sk89q.worldguard.util.Texts;
import com.sk89q.worldguard.util.TranslatedCommandException;
import javax.annotation.Nullable;

import com.sk89q.minecraft.util.commands.CommandException;
import com.sk89q.worldedit.extension.platform.Actor;
import com.sk89q.worldedit.forge.ForgeAdapter;
import com.sk89q.worldedit.util.formatting.text.TextComponent;
import com.sk89q.worldedit.util.report.ReportList;
import com.sk89q.worldedit.world.World;
import com.sk89q.worldguard.protection.flags.Flag;
import fr.eriniumgroup.roleplay.core.rights.Rights;
import fr.eriniumgroup.roleplay.protection.adapter.Permissions;
import fr.eriniumgroup.roleplay.protection.logic.FlagStatus;
import com.sk89q.worldedit.world.gamemode.GameMode;
import com.sk89q.worldedit.world.gamemode.GameModes;
import com.sk89q.worldguard.LocalPlayer;
import com.sk89q.worldguard.config.ConfigurationManager;
import com.sk89q.worldguard.internal.platform.DebugHandler;
import com.sk89q.worldguard.internal.platform.StringMatcher;
import com.sk89q.worldguard.internal.platform.WorldGuardPlatform;
import com.sk89q.worldguard.protection.flags.FlagContext;
import com.sk89q.worldguard.protection.regions.RegionContainer;
import com.sk89q.worldguard.session.SessionManager;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeProfileService;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeWorlds;
import net.minecraft.server.MinecraftServer;
import java.util.List;
import java.util.ArrayList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.versions.forge.ForgeVersion;
import org.enginehub.squirrelid.cache.ProfileCache;
import org.enginehub.squirrelid.resolver.ProfileService;

import java.nio.file.Path;

/** La plateforme de WorldGuard pour un serveur Forge. Une instance par demarrage de serveur. */
public final class ForgePlatform implements WorldGuardPlatform {

    private final MinecraftServer server;
    private final Path directory;
    private final ForgeConfigurationManager configuration;
    private final ForgeRegionContainer regions;
    private final ForgeSessionManager sessions;
    private final ForgeProfileService profiles;
    private final ForgeStringMatcher matcher;

    public ForgePlatform(MinecraftServer server) {
        this.sessions = new ForgeSessionManager(server);
        this.server = server;
        this.directory = server.getWorldPath(LevelResource.ROOT).resolve("erinium_roleplay").resolve("worldguard");
        this.configuration = new ForgeConfigurationManager(server, directory);
        this.regions = new ForgeRegionContainer();
        this.matcher = new ForgeStringMatcher(server);
        this.profiles = new ForgeProfileService(
                // Nom du fichier : net.minecraft.server.Services.USERID_CACHE_FILE, qui est prive.
                server.getServerDirectory().toPath().resolve("usercache.json"));
    }

    @Override
    public String getPlatformName() {
        return "Forge";
    }

    @Override
    public String getPlatformVersion() {
        return ForgeVersion.getVersion();
    }

    @Override
    public void notifyFlagContextCreate(FlagContext.FlagContextBuilder flagContextBuilder) {
        // Rien a ajouter au contexte des flags sur Forge.
    }

    @Override
    public ConfigurationManager getGlobalStateManager() {
        return configuration;
    }

    @Override
    public StringMatcher getMatcher() {
        return matcher;
    }

    @Override
    public SessionManager getSessionManager() {
        return sessions;
    }

    @Override
    public void broadcastNotification(String message) {
        broadcastNotification(TextComponent.of(message));
    }

    @Override
    public void broadcastNotification(TextComponent component) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (Rights.has(player, "worldguard.notify", player.hasPermissions(Permissions.ADMIN_LEVEL))) {
                Actor actor = ForgeAdapter.adaptPlayer(player);
                actor.print(component);
            }
        }
    }

    @Override
    public void load() {
        configuration.load();
        regions.initialize();
    }

    @Override
    public void unload() {
        regions.unload();
        regions.shutdown();
        configuration.unload();
    }

    @Override
    public RegionContainer getRegionContainer() {
        return regions;
    }

    /** Le meme conteneur, avec les operations propres a Forge. */
    public ForgeRegionContainer forgeRegions() {
        return regions;
    }

    @Override
    public DebugHandler getDebugHandler() {
        return new DebugHandler() {
            @Override
            public void testBreak(Actor sender, LocalPlayer target, boolean fromTarget, boolean stackTraceMode)
                    throws CommandException {
                throw unavailable();
            }

            @Override
            public void testPlace(Actor sender, LocalPlayer target, boolean fromTarget, boolean stackTraceMode)
                    throws CommandException {
                throw unavailable();
            }

            @Override
            public void testInteract(Actor sender, LocalPlayer target, boolean fromTarget, boolean stackTraceMode)
                    throws CommandException {
                throw unavailable();
            }

            @Override
            public void testDamage(Actor sender, LocalPlayer target, boolean fromTarget, boolean stackTraceMode)
                    throws CommandException {
                throw unavailable();
            }

            private TranslatedCommandException unavailable() {
                return Texts.error("wg.debug_unavailable");
            }
        };
    }

    @Override
    public GameMode getDefaultGameMode() {
        return GameModes.get(server.getDefaultGameType().getName());
    }

    @Override
    public Path getConfigDir() {
        return directory;
    }

    @Override
    @Deprecated(forRemoval = true)
    public void stackPlayerInventory(LocalPlayer localPlayer) {
        // Commande /stack de l'ancien WorldGuard : non reprise.
    }

    @Override
    public void addPlatformReports(ReportList report) {
        // Aucun rapport propre a Forge (/wg report n'est pas repris).
    }

    @Override
    public ProfileService createProfileService(ProfileCache profileCache) {
        // Les noms des joueurs deja venus sont connus des le demarrage (affichage des proprietaires).
        profiles.known().forEach(profileCache::put);
        return profiles;
    }

    public ForgeProfileService profiles() {
        return profiles;
    }

    @Override
    public List<World> getWorlds() {
        List<World> worlds = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) {
            worlds.add(ForgeWorlds.world(level));
        }
        return worlds;
    }

    @Override
    @Nullable
    public com.sk89q.worldedit.util.formatting.text.Component getFlagNotice(Flag<?> flag) {
        return switch (FlagStatus.of(flag)) {
            case ENFORCED -> null;
            case PENDING -> Texts.of("wg.flag.pending");
            case NOT_APPLICABLE -> Texts.of("wg.flag.not_applicable");
        };
    }

    @Override
    public String getWorldKey(World world) {
        return ForgeWorlds.key(ForgeWorlds.level(world));
    }
}
