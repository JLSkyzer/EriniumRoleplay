package fr.eriniumgroup.roleplay.protection.logic;

import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.item.ArmorStandItem;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.EndCrystalItem;
import net.minecraft.world.item.HangingEntityItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.MinecartItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Quels flags gouvernent un clic sur un bloc ou avec un objet. Les familles sont celles de
 * {@code RegionProtectionListener.onUseBlock} et de {@code Materials} du plugin : un bloc qu'un clic ne modifie pas
 * n'est pas controle.
 */
public final class UseRules {

    /** @param what ce que le joueur essayait de faire, pour le message de refus */
    public record Check(String what, StateFlag[] flags) {
    }

    private UseRules() {
    }

    @Nullable
    public static Check of(BlockState state, @Nullable BlockEntity entity) {
        Block block = state.getBlock();
        if (isBuildingIfUsed(block)) {
            return check("utiliser ceci");
        }
        if (isInventory(block) || entity instanceof Container) {
            return check("ouvrir ceci", Flags.CHEST_ACCESS);
        }
        if (state.is(BlockTags.ANVIL)) {
            return check("utiliser ceci", Flags.USE_ANVIL);
        }
        if (state.is(BlockTags.BEDS)) {
            return check("dormir", Flags.INTERACT, Flags.SLEEP);
        }
        if (block instanceof RespawnAnchorBlock) {
            return check("utiliser les ancres de réapparition", Flags.INTERACT, Flags.RESPAWN_ANCHORS);
        }
        if (block instanceof TntBlock) {
            return check("utiliser des explosifs", Flags.INTERACT, Flags.TNT);
        }
        if (isUse(state, block)) {
            return check("utiliser ceci", Flags.INTERACT, Flags.USE);
        }
        // Un bloc ajoute par un mod est suppose reagir au clic, comme un bloc inconnu du plugin.
        if (isOtherInteractive(state, block)
                || !"minecraft".equals(BuiltInRegistries.BLOCK.getKey(block).getNamespace())) {
            return check("utiliser ceci", Flags.INTERACT);
        }
        return null;
    }

    /** Le bloc vise et, pour un lit ou un grand coffre, son autre moitie (la porte est une seule piece). */
    public static List<BlockPos> connected(BlockState state, BlockPos pos) {
        if (state.getBlock() instanceof BedBlock) {
            return List.of(pos, pos.relative(BedBlock.getConnectedDirection(state)));
        }
        if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            return List.of(pos, pos.relative(ChestBlock.getConnectedDirection(state)));
        }
        return List.of(pos);
    }

    /** Les flags d'un objet qui fait apparaitre une entite, ou {@code null} pour les autres objets. */
    @Nullable
    public static StateFlag[] placingEntity(Item item) {
        if (item instanceof BoatItem || item instanceof MinecartItem) {
            return new StateFlag[]{Flags.PLACE_VEHICLE};
        }
        if (item instanceof HangingEntityItem || item instanceof ArmorStandItem || item instanceof EndCrystalItem
                || item instanceof SpawnEggItem) {
            return new StateFlag[0];
        }
        return null;
    }

    private static Check check(String what, StateFlag... flags) {
        return new Check(what, flags);
    }

    private static boolean isBuildingIfUsed(Block block) {
        return block instanceof RepeaterBlock || block instanceof ComparatorBlock || block instanceof CakeBlock
                || block instanceof DragonEggBlock || block instanceof FlowerPotBlock
                || block instanceof AbstractCandleBlock || block instanceof SignBlock;
    }

    private static boolean isInventory(Block block) {
        return block instanceof ChestBlock || block instanceof JukeboxBlock || block instanceof DispenserBlock
                || block instanceof AbstractFurnaceBlock || block instanceof BrewingStandBlock
                || block instanceof HopperBlock || block instanceof BarrelBlock || block instanceof ShulkerBoxBlock
                || block instanceof ChiseledBookShelfBlock || block instanceof DecoratedPotBlock;
    }

    private static boolean isUse(BlockState state, Block block) {
        return state.is(BlockTags.BUTTONS) || state.is(BlockTags.DOORS) || state.is(BlockTags.TRAPDOORS)
                || state.is(BlockTags.FENCE_GATES) || state.is(BlockTags.PRESSURE_PLATES)
                || block instanceof LeverBlock || block instanceof LecternBlock || block instanceof EnchantmentTableBlock
                || block instanceof BellBlock || block instanceof LoomBlock || block instanceof CartographyTableBlock
                || block instanceof StonecutterBlock || block instanceof GrindstoneBlock;
    }

    private static boolean isOtherInteractive(BlockState state, Block block) {
        return state.is(BlockTags.CAULDRONS) || state.is(BlockTags.BEEHIVES) || state.is(BlockTags.CAMPFIRES)
                || block instanceof ComposterBlock || block instanceof NoteBlock || block instanceof DaylightDetectorBlock
                || block instanceof SweetBerryBushBlock || block instanceof CaveVines
                || block instanceof RedStoneWireBlock || block instanceof BeaconBlock || block instanceof CommandBlock;
    }
}
