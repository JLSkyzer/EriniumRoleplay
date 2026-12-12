package fr.eriniumgroup.roleplay.protection.adapter;

import com.sk89q.worldedit.forge.ForgeAdapter;
import com.sk89q.worldedit.world.World;
import net.minecraft.server.level.ServerLevel;

/** Passage entre les mondes de Minecraft et ceux de WorldEdit. */
public final class ForgeWorlds {

    private ForgeWorlds() {
    }

    public static World world(ServerLevel level) {
        return ForgeAdapter.adapt(level);
    }

    public static ServerLevel level(World world) {
        return ForgeAdapter.adapt(world);
    }

    public static String key(ServerLevel level) {
        return WorldKeys.of(level.getServer().getWorldData().getLevelName(), level.dimension().location().toString());
    }
}
