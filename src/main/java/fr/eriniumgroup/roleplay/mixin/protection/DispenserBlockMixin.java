package fr.eriniumgroup.roleplay.mixin.protection;

import fr.eriniumgroup.roleplay.protection.event.DispenserProtectionHandler;
import fr.eriniumgroup.roleplay.protection.logic.DispenserRules;
import net.minecraft.core.BlockSource;
import net.minecraft.core.dispenser.DispenseItemBehavior;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DispenserBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Forge n'annonce pas le tir d'un distributeur. Le tir refusé rend l'objet tel quel ; pendant le tir, la case du
 * distributeur est retenue pour marquer ce qu'il lance. {@code DropperBlock} redéfinit cette méthode : un dropper reste
 * libre, comme avec le plugin.
 */
@Mixin(DispenserBlock.class)
public abstract class DispenserBlockMixin {

    @Redirect(method = "dispenseFrom", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/dispenser/DispenseItemBehavior;dispense(Lnet/minecraft/core/BlockSource;Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack eriniumDispense(DispenseItemBehavior behavior, BlockSource source, ItemStack stack) {
        if (DispenserRules.refuses(source.getLevel(), source.getPos(), source.getBlockState(), stack)) {
            return stack;
        }
        DispenserProtectionHandler.begin(source.getPos());
        try {
            return behavior.dispense(source, stack);
        } finally {
            DispenserProtectionHandler.end();
        }
    }
}
