package fr.eriniumgroup.roleplay.protection.event;

import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import fr.eriniumgroup.roleplay.protection.logic.ProtectionGuard;
import fr.eriniumgroup.roleplay.protection.logic.UseRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PlaceOnWaterBlockItem;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DragonEggBlock;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.entity.player.FillBucketEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.List;

/**
 * Casser, poser et utiliser. Priorite haute : les autres mods voient le geste deja refuse. Un evenement deja annule
 * n'est jamais retabli.
 */
public final class BuildProtectionHandler {

    private static final double REACH = 5;

    private BuildProtectionHandler() {
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (event.getPlayer() instanceof ServerPlayer player && event.getLevel() instanceof ServerLevel level
                && !ProtectionGuard.canBuild(player, level, event.getPos(), "break that block", Flags.BLOCK_BREAK)) {
            event.setCanceled(true);
        }
    }

    /** Couvre aussi tout changement de bloc fait par un objet (briquet, poudre d'os, houe) : Forge les rejoue ici. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        List<BlockSnapshot> placed = event instanceof BlockEvent.EntityMultiPlaceEvent multiple
                ? multiple.getReplacedBlockSnapshots()
                : List.of(event.getBlockSnapshot());
        for (BlockSnapshot snapshot : placed) {
            if (!canPlace(player, level, snapshot.getPos())) {
                event.setCanceled(true);
                resync(player);
                return;
            }
        }
    }

    private static boolean canPlace(ServerPlayer player, ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof BaseFireBlock) {
            return ProtectionGuard.canBuild(player, level, pos, "place fire", Flags.BLOCK_PLACE, Flags.LIGHTER);
        }
        if (state.is(Blocks.FROSTED_ICE)) {
            return ProtectionGuard.canBuild(player, level, pos, null, Flags.BLOCK_PLACE, Flags.FROSTED_ICE_FORM);
        }
        return ProtectionGuard.canBuild(player, level, pos, "place that block", Flags.BLOCK_PLACE);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onTrample(BlockEvent.FarmlandTrampleEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        boolean allowed = event.getEntity() instanceof ServerPlayer player
                ? ProtectionGuard.canBuild(player, level, event.getPos(), null, Flags.BLOCK_BREAK, Flags.TRAMPLE_BLOCKS)
                : ProtectionGuard.allows(level, event.getPos(), null, Flags.TRAMPLE_BLOCKS);
        if (!allowed) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onToolModification(BlockEvent.BlockToolModificationEvent event) {
        if (!event.isSimulated() && event.getPlayer() instanceof ServerPlayer player
                && event.getLevel() instanceof ServerLevel level
                && !ProtectionGuard.canBuild(player, level, event.getPos(), "change that block", Flags.BLOCK_PLACE)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        BlockPos pos = event.getPos();
        if (event.getUseBlock() != Event.Result.DENY && !canUse(player, level, pos)) {
            event.setUseBlock(Event.Result.DENY);
        }
        StateFlag[] placing = UseRules.placingEntity(event.getItemStack().getItem());
        Direction face = event.getFace();
        if (placing != null && face != null
                && !ProtectionGuard.canBuild(player, level, pos.relative(face), "place things", placing)) {
            event.setUseItem(Event.Result.DENY);
            resync(player);
        }
    }

    /** Seuls l'oeuf de dragon et le bloc musical reagissent au clic gauche ; la casse passe par onBreak. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getLevel() instanceof ServerLevel level) {
            BlockState state = level.getBlockState(event.getPos());
            if ((state.getBlock() instanceof DragonEggBlock || state.getBlock() instanceof NoteBlock)
                    && !canUse(player, level, event.getPos())) {
                event.setCanceled(true);
            }
        }
    }

    private static boolean canUse(ServerPlayer player, ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        UseRules.Check check = UseRules.of(state, level.getBlockEntity(pos));
        if (check == null) {
            return true;
        }
        for (BlockPos part : UseRules.connected(state, pos)) {
            if (!ProtectionGuard.canBuild(player, level, part, check.what(), check.flags())) {
                return false;
            }
        }
        return true;
    }

    /** Objets poses sur l'eau : ils visent sans cliquer de bloc et ne passent par aucun evenement de pose. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        Item item = event.getItemStack().getItem();
        boolean boat = item instanceof BoatItem;
        if (!(boat || item instanceof PlaceOnWaterBlockItem)
                || !(event.getEntity() instanceof ServerPlayer player) || !(event.getLevel() instanceof ServerLevel level)
                || !(player.pick(REACH, 0, true) instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            return;
        }
        boolean allowed = boat
                ? ProtectionGuard.canBuild(player, level, hit.getBlockPos(), "place vehicles", Flags.PLACE_VEHICLE)
                : ProtectionGuard.canBuild(player, level, hit.getBlockPos().above(), "place that block", Flags.BLOCK_PLACE);
        if (!allowed) {
            event.setCanceled(true);
            resync(player);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onBucket(FillBucketEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(event.getLevel() instanceof ServerLevel level)
                || !(event.getTarget() instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            return;
        }
        ItemStack bucket = event.getEmptyBucket(); // Le seau tenu, plein ou vide.
        BlockPos pos = hit.getBlockPos();
        boolean allowed;
        if (!(bucket.getItem() instanceof BucketItem item) || item.getFluid() == Fluids.EMPTY) {
            allowed = ProtectionGuard.canBuild(player, level, pos, "use that bucket", Flags.BLOCK_BREAK);
        } else {
            // Meme case que le seau : dans le bloc vise s'il peut contenir l'eau, sinon contre la face visee.
            BlockState state = level.getBlockState(pos);
            boolean inside = state.getBlock() instanceof LiquidBlockContainer container
                    && container.canPlaceLiquid(level, pos, state, item.getFluid());
            allowed = ProtectionGuard.canBuild(player, level, inside ? pos : pos.relative(hit.getDirection()),
                    "place that block", Flags.BLOCK_PLACE);
        }
        if (!allowed) {
            event.setCanceled(true);
            resync(player);
        }
    }

    /** Le client a deja montre le geste (bloc pose, seau vide) : lui rendre son inventaire. */
    private static void resync(ServerPlayer player) {
        player.containerMenu.sendAllDataToRemote();
    }
}
