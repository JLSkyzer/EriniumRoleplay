package fr.eriniumgroup.roleplay.mixin.protection;

import fr.eriniumgroup.roleplay.protection.logic.PlayerStateRules;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Mixin : {@code LivingHealEvent} ne dit pas d'où vient la vie rendue ; l'annuler priverait aussi des potions. Seuls les
 * soins de la nourriture passent ici.
 */
@Mixin(FoodData.class)
public abstract class FoodDataMixin {

    @Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;heal(F)V"))
    private void erinium$naturalRegen(Player player, float amount) {
        if (!PlayerStateRules.refusesRegen(player)) {
            player.heal(amount);
        }
    }
}
