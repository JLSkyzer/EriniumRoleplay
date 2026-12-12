package fr.eriniumgroup.roleplay.protection.platform;

import com.sk89q.worldedit.util.report.Unreported;
import com.sk89q.worldedit.world.World;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.config.WorldConfiguration;
import com.sk89q.worldguard.config.YamlConfigurationManager;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeWorlds;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import java.io.File;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Configuration globale ({@code config.yml}) et configuration par monde ({@code worlds/<cle>/config.yml}). */
public final class ForgeConfigurationManager extends YamlConfigurationManager {

    @Unreported
    private final MinecraftServer server;
    @Unreported
    private final Path directory;
    @Unreported
    private final Map<String, ForgeWorldConfiguration> worlds = new ConcurrentHashMap<>();

    public ForgeConfigurationManager(MinecraftServer server, Path directory) {
        this.server = server;
        this.directory = directory;
    }

    @Override
    public File getDataFolder() {
        return directory.toFile();
    }

    @Override
    public void copyDefaults() {
        ForgeWorldConfiguration.createIfMissing(new File(getDataFolder(), "config.yml"));
    }

    @Override
    public void unload() {
        worlds.clear();
    }

    @Override
    public void postLoad() {
        for (ServerLevel level : server.getAllLevels()) {
            get(ForgeWorlds.world(level));
        }
        getConfig().save();
    }

    @Override
    public WorldConfiguration get(World world) {
        return worlds.computeIfAbsent(WorldGuard.worldKey(world),
                key -> new ForgeWorldConfiguration(key, new File(getWorldsDataFolder(), key), getConfig()));
    }
}
