package fr.eriniumgroup.roleplay.protection.logic;

import com.sk89q.worldedit.util.Location;
import com.sk89q.worldedit.world.World;
import com.sk89q.worldguard.LocalPlayer;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.commands.CommandUtils;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import com.sk89q.worldguard.protection.regions.RegionQuery;
import fr.eriniumgroup.roleplay.protection.ProtectionFeature;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeLocalPlayer;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeWorlds;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** La question que posent tous les gestionnaires d'evenements : ce geste est-il permis a cet endroit ? */
public final class ProtectionGuard {

    /** Comme le plugin : au plus un message de refus toutes les demi-secondes par joueur. */
    private static final long MESSAGE_DELAY_MS = 500;
    private static final Map<UUID, Long> LAST_MESSAGE = new ConcurrentHashMap<>();

    private ProtectionGuard() {
    }

    /**
     * Regle de construction : membre ou proprietaire de la zone, sauf si un des flags l'autorise ou l'interdit.
     * Les operateurs passent outre.
     *
     * @param what ce que le joueur essayait de faire, pour le message de refus ; {@code null} refuse sans rien dire
     */
    public static boolean canBuild(ServerPlayer player, ServerLevel level, BlockPos pos, @Nullable String what,
                                   StateFlag... flags) {
        if (!ProtectionFeature.isRunning()) {
            return true;
        }
        LocalPlayer local = ForgeLocalPlayer.of(player);
        World world = ForgeWorlds.world(level);
        if (isExempt(player, local, world)) {
            return true;
        }
        Location location = location(world, pos);
        RegionQuery query = query();
        if (query.testBuild(location, local, flags)) {
            return true;
        }
        if (what != null) {
            tell(player, local, query.queryValue(location, local, Flags.DENY_MESSAGE), what);
        }
        return false;
    }

    /** Flags d'etat seuls, sans regle d'appartenance : pour ce qui n'est pas un geste de construction. */
    public static boolean allows(ServerLevel level, BlockPos pos, @Nullable ServerPlayer player, StateFlag... flags) {
        if (!ProtectionFeature.isRunning()) {
            return true;
        }
        LocalPlayer local = player == null ? null : ForgeLocalPlayer.of(player);
        return query().testState(location(ForgeWorlds.world(level), pos), local, flags);
    }

    private static boolean isExempt(ServerPlayer player, LocalPlayer local, World world) {
        if (player instanceof FakePlayer
                && WorldGuard.getInstance().getPlatform().getGlobalStateManager().get(world).fakePlayerBuildOverride) {
            return true;
        }
        return WorldGuard.getInstance().getPlatform().getSessionManager().hasBypass(local, world);
    }

    private static RegionQuery query() {
        return WorldGuard.getInstance().getPlatform().getRegionContainer().createQuery();
    }

    private static Location location(World world, BlockPos pos) {
        return new Location(world, pos.getX(), pos.getY(), pos.getZ());
    }

    private static void tell(ServerPlayer player, LocalPlayer local, @Nullable String message, String what) {
        long now = System.currentTimeMillis();
        Long last = LAST_MESSAGE.get(player.getUUID());
        if (message == null || message.isEmpty() || last != null && now - last < MESSAGE_DELAY_MS) {
            return;
        }
        LAST_MESSAGE.put(player.getUUID(), now);
        String text = WorldGuard.getInstance().getPlatform().getMatcher().replaceMacros(local, message);
        local.printRaw(CommandUtils.replaceColorMacros(text).replace("%what%", what));
    }
}
