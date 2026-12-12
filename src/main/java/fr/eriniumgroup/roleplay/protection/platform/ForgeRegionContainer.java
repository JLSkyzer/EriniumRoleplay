package fr.eriniumgroup.roleplay.protection.platform;

import com.sk89q.worldedit.world.World;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.managers.RegionManager;
import com.sk89q.worldguard.protection.regions.RegionContainer;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeWorlds;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * Conteneur des regions de chaque monde. Le cache des requetes est vide regulierement, comme sous Bukkit : sans cela
 * une region modifiee ne serait pas vue aux positions deja interrogees.
 */
public final class ForgeRegionContainer extends RegionContainer {

    /** En ticks serveur, comme le plugin. */
    private static final int CACHE_INVALIDATION_INTERVAL = 2;

    private final MinecraftServer server;
    private int ticks;

    public ForgeRegionContainer(MinecraftServer server) {
        this.server = server;
    }

    @Override
    protected void loadWorlds() {
        // Les mondes sont lus sur le serveur : au demarrage, WorldEdit n'a pas forcement encore publie les siens.
        synchronized (lock) {
            for (ServerLevel level : server.getAllLevels()) {
                load(ForgeWorlds.world(level));
            }
        }
    }

    @Override
    protected RegionManager load(World world) {
        if (!WorldGuard.getInstance().getPlatform().getGlobalStateManager().get(world).useRegions) {
            return null;
        }
        synchronized (lock) {
            return container.load(WorldGuard.worldKey(world));
        }
    }

    public void loadLevel(ServerLevel level) {
        load(ForgeWorlds.world(level));
    }

    public void unloadLevel(ServerLevel level) {
        unload(ForgeWorlds.world(level));
    }

    public void tick() {
        if (++ticks >= CACHE_INVALIDATION_INTERVAL) {
            ticks = 0;
            cache.invalidateAll();
        }
    }

    public void shutdown() {
        container.shutdown();
    }
}
