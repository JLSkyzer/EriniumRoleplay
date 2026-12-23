package fr.eriniumgroup.roleplay.protection.logic;

import com.sk89q.worldedit.util.Location;
import com.sk89q.worldedit.world.World;
import com.sk89q.worldguard.LocalPlayer;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.commands.CommandUtils;
import com.sk89q.worldguard.protection.association.DelayedRegionOverlapAssociation;
import com.sk89q.worldguard.protection.association.RegionAssociable;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import com.sk89q.worldguard.protection.regions.RegionQuery;
import fr.eriniumgroup.roleplay.protection.ProtectionFeature;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeLocalPlayer;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeWorlds;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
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
     * @param what le geste refusé ({@code protection.what.<geste>}) ; {@code null} refuse sans rien dire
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
            tell(player, local, query.queryValue(location, local, Flags.DENY_MESSAGE), DenyMessages.what(what));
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

    /** Le flag est refuse ici ; un flag sans valeur ne refuse rien (tnt, block-trampling). */
    public static boolean denies(ServerLevel level, BlockPos pos, StateFlag flag) {
        if (!ProtectionFeature.isRunning()) {
            return false;
        }
        return query().queryState(location(ForgeWorlds.world(level), pos), (RegionAssociable) null, flag)
                == StateFlag.State.DENY;
    }

    /** Comme le plugin : le combat entre joueurs se juge aux deux endroits, et les operateurs n'y echappent pas. */
    public static boolean canPvp(ServerPlayer attacker, ServerPlayer victim, ServerLevel level) {
        if (!ProtectionFeature.isRunning()) {
            return true;
        }
        LocalPlayer local = ForgeLocalPlayer.of(attacker);
        World world = ForgeWorlds.world(level);
        if (isFakePlayerExempt(attacker, world)) {
            return true;
        }
        Location target = location(world, victim.blockPosition());
        RegionQuery query = query();
        if (query.testBuild(target, local, Flags.PVP)
                && query.queryState(location(world, attacker.blockPosition()), local, Flags.PVP) != StateFlag.State.DENY
                && query.queryState(target, local, Flags.PVP) != StateFlag.State.DENY) {
            return true;
        }
        tell(attacker, local, query.queryValue(target, local, Flags.DENY_MESSAGE), DenyMessages.what("pvp"));
        return false;
    }

    /** Geste d'une machine : permis si la zone d'ou il part a ce droit sur la case visee. */
    public static boolean allowsFrom(ServerLevel level, BlockPos origin, BlockPos target, StateFlag... flags) {
        if (!ProtectionFeature.isRunning()) {
            return true;
        }
        World world = ForgeWorlds.world(level);
        RegionQuery query = query();
        RegionAssociable source = new DelayedRegionOverlapAssociation(query, location(world, origin),
                WorldGuard.getInstance().getPlatform().getGlobalStateManager().get(world).useMaxPriorityAssociation);
        return query.testBuild(location(world, target), source, flags);
    }

    private static boolean isExempt(ServerPlayer player, LocalPlayer local, World world) {
        return isFakePlayerExempt(player, world)
                || WorldGuard.getInstance().getPlatform().getSessionManager().hasBypass(local, world);
    }

    private static boolean isFakePlayerExempt(ServerPlayer player, World world) {
        return player instanceof FakePlayer
                && WorldGuard.getInstance().getPlatform().getGlobalStateManager().get(world).fakePlayerBuildOverride;
    }

    private static RegionQuery query() {
        return WorldGuard.getInstance().getPlatform().getRegionContainer().createQuery();
    }

    private static Location location(World world, BlockPos pos) {
        return new Location(world, pos.getX(), pos.getY(), pos.getZ());
    }

    private static void tell(ServerPlayer player, LocalPlayer local, @Nullable String message, Component what) {
        long now = System.currentTimeMillis();
        Long last = LAST_MESSAGE.get(player.getUUID());
        if (message == null || message.isEmpty() || last != null && now - last < MESSAGE_DELAY_MS) {
            return;
        }
        LAST_MESSAGE.put(player.getUUID(), now);
        say(local, message, what);
    }

    /** Le message par défaut traduit, ou le texte du staff ; rien si la région n'a pas de message. */
    public static void say(LocalPlayer local, @Nullable String message, Component what) {
        if (message == null || message.isEmpty()) {
            return;
        }
        Component refusal = DenyMessages.standard(message, what);
        if (refusal == null) {
            String text = WorldGuard.getInstance().getPlatform().getMatcher().replaceMacros(local, message);
            refusal = DenyMessages.custom(CommandUtils.replaceColorMacros(text), what);
        }
        ((ForgeLocalPlayer) local).send(refusal);
    }

    private static final String ORIGIN = "erinium_roleplay:origin";

    /** Retient la case d'où une entité a été lancée. */
    public static void markOrigin(Entity entity, BlockPos origin) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("version", 1);
        tag.putLong("pos", origin.asLong());
        entity.getPersistentData().put(ORIGIN, tag);
    }

    @Nullable
    public static BlockPos markedOrigin(Entity entity) {
        CompoundTag data = entity.getPersistentData();
        return data.contains(ORIGIN, Tag.TAG_COMPOUND) ? BlockPos.of(data.getCompound(ORIGIN).getLong("pos")) : null;
    }

    /** D'où une entité agit : la case qui l'a lancée, sinon sa position. */
    public static BlockPos originOf(Entity entity) {
        BlockPos marked = markedOrigin(entity);
        return marked != null ? marked : entity.blockPosition();
    }
}
