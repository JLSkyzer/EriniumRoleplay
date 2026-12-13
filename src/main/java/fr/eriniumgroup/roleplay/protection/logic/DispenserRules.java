package fr.eriniumgroup.roleplay.protection.logic;

import com.sk89q.worldguard.protection.flags.Flags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ArmorStandItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.EndCrystalItem;
import net.minecraft.world.item.FlintAndSteelItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MinecartItem;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.SolidBucketItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Ce qu'un distributeur a le droit de faire, jugé comme une construction depuis sa case. Éjecter un objet n'est pas jugé :
 * seuls les objets qui agissent sur le monde le sont.
 */
public final class DispenserRules {

    private DispenserRules() {
    }

    public static boolean refuses(ServerLevel level, BlockPos dispenser, BlockState state, ItemStack stack) {
        Direction facing = state.getValue(DispenserBlock.FACING);
        BlockPos placed = dispenser.relative(facing);
        Item item = stack.getItem();
        if (item == Items.TNT) {
            // Comme le plugin : la TNT demande aussi le droit sur la case visée au-delà.
            return !ProtectionGuard.allowsFrom(level, dispenser, placed, Flags.BLOCK_PLACE, Flags.TNT)
                    || !ProtectionGuard.allowsFrom(level, dispenser, placed.relative(facing), Flags.INTERACT, Flags.TNT);
        }
        if (item instanceof BoatItem || item instanceof MinecartItem) {
            return !ProtectionGuard.allowsFrom(level, dispenser, placed, Flags.BLOCK_PLACE, Flags.PLACE_VEHICLE);
        }
        if (item instanceof FlintAndSteelItem) {
            return !ProtectionGuard.allowsFrom(level, dispenser, placed, Flags.BLOCK_PLACE, Flags.LIGHTER);
        }
        return actsOnWorld(item) && !ProtectionGuard.allowsFrom(level, dispenser, placed, Flags.BLOCK_PLACE);
    }

    private static boolean actsOnWorld(Item item) {
        return item instanceof BucketItem || item instanceof SolidBucketItem || item instanceof BoneMealItem
                || item instanceof ArmorStandItem || item instanceof EndCrystalItem || item instanceof SpawnEggItem
                || item instanceof ShearsItem || item == Items.GLASS_BOTTLE || item.getClass() == PotionItem.class
                || item == Items.CARVED_PUMPKIN || item == Items.WITHER_SKELETON_SKULL || item == Items.GLOWSTONE
                || item instanceof BlockItem block && block.getBlock() instanceof ShulkerBoxBlock;
    }
}
