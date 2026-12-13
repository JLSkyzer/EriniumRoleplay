package fr.eriniumgroup.roleplay.protection.event;

import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import fr.eriniumgroup.roleplay.protection.logic.ProtectionGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.event.entity.living.LivingDestroyBlockEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.Set;

/** Le décor modifié par des créatures et par la lave, là où Forge publie un événement. */
public final class WorldProtectionHandler {

    /** Ce que le plugin compte comme culture, en plus des blocs de l'étiquette {@code minecraft:crops}. */
    private static final Set<Block> OTHER_CROPS = Set.of(Blocks.PUMPKIN, Blocks.MELON, Blocks.CACTUS, Blocks.SUGAR_CANE,
            Blocks.BAMBOO, Blocks.BAMBOO_SAPLING, Blocks.SWEET_BERRY_BUSH, Blocks.NETHER_WART, Blocks.CAVE_VINES,
            Blocks.CAVE_VINES_PLANT, Blocks.COCOA);
    private static final Set<Block> VINES = Set.of(Blocks.VINE, Blocks.KELP, Blocks.TWISTING_VINES,
            Blocks.WEEPING_VINES, Blocks.CAVE_VINES, Blocks.CAVE_VINES_PLANT);

    private WorldProtectionHandler() {
    }

    @SubscribeEvent
    public static void onLivingDestroy(LivingDestroyBlockEvent event) {
        if (!(event.getEntity().level() instanceof ServerLevel level)) {
            return;
        }
        StateFlag flag = event.getEntity() instanceof EnderDragon ? Flags.ENDERDRAGON_BLOCK_DAMAGE
                : event.getEntity() instanceof WitherBoss ? Flags.WITHER_DAMAGE : null;
        if (flag != null && ProtectionGuard.denies(level, event.getPos(), flag)) {
            event.setCanceled(true);
        }
    }

    /** Les cultures et les lianes qui poussent d'elles-mêmes (la poudre d'os n'est pas concernée). */
    @SubscribeEvent
    public static void onCropGrow(BlockEvent.CropGrowEvent.Pre event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        Block plant = growingPlant(level, event.getPos(), event.getState());
        boolean crop = plant.defaultBlockState().is(BlockTags.CROPS) || OTHER_CROPS.contains(plant);
        if (crop && ProtectionGuard.denies(level, event.getPos(), Flags.CROP_GROWTH)
                || VINES.contains(plant) && ProtectionGuard.denies(level, event.getPos(), Flags.VINE_GROWTH)) {
            event.setResult(Event.Result.DENY);
        }
    }

    /** Les lianes à tête annoncent la case qu'elles visent (air ou eau), pas la leur : la tête est à côté. */
    private static Block growingPlant(ServerLevel level, BlockPos pos, BlockState announced) {
        if (!announced.isAir() && !announced.is(Blocks.WATER)) {
            return announced.getBlock();
        }
        BlockState below = level.getBlockState(pos.below());
        if (below.is(Blocks.TWISTING_VINES) || below.is(Blocks.KELP)) {
            return below.getBlock();
        }
        BlockState above = level.getBlockState(pos.above());
        return above.is(Blocks.WEEPING_VINES) || above.is(Blocks.CAVE_VINES) ? above.getBlock() : announced.getBlock();
    }

    @SubscribeEvent
    public static void onEntityPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() instanceof EnderMan && event.getLevel() instanceof ServerLevel level
                && ProtectionGuard.denies(level, event.getPos(), Flags.ENDER_BUILD)) {
            event.setCanceled(true);
        }
    }

    /**
     * La lave qui allume un feu ou qui durcit au contact de l'eau. Forge ignore l'annulation de cet événement : un refus
     * remet le bloc d'origine.
     */
    @SubscribeEvent
    public static void onFluidPlaceBlock(BlockEvent.FluidPlaceBlockEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        BlockPos pos = event.getPos();
        BlockState placed = event.getNewState();
        boolean refused;
        if (placed.getBlock() instanceof BaseFireBlock) {
            refused = !ProtectionGuard.allowsFrom(level, event.getLiquidPos(), pos,
                    Flags.BLOCK_PLACE, Flags.LIGHTER, Flags.LAVA_FIRE);
        } else {
            refused = event.getOriginalState().getFluidState().getType().isSame(Fluids.LAVA)
                    && placed.getFluidState().isEmpty()
                    && ProtectionGuard.denies(level, pos, Flags.LAVA_HARDEN);
        }
        if (refused) {
            event.setNewState(event.getOriginalState());
        }
    }
}
