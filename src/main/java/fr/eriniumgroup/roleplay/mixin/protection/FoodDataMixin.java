package fr.eriniumgroup.roleplay.mixin.protection;

import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Shadow;
import fr.eriniumgroup.roleplay.protection.logic.PlayerStateRules;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Mixin : {@code LivingHealEvent} ne dit pas d'où vient la vie rendue ; l'annuler priverait aussi des potions. Seuls les
 * soins de la nourriture passent ici. La faim est retenue ici aussi, juste avant que vanilla n'entame la barre.
 */
@Mixin(FoodData.class)
public abstract class FoodDataMixin {

    @Shadow
    private float saturationLevel;
    @Shadow
    private float exhaustionLevel;

    // La saturation baisse toujours ; une fois vide, vanilla n'entame la barre qu'au-delà de 4 d'effort.
    @Inject(method = "tick", at = @At("HEAD"))
    private void erinium$hungerDrain(Player player, CallbackInfo ci) {
        if (saturationLevel <= 0.0F && exhaustionLevel > 4.0F && PlayerStateRules.keepsFood(player)) {
            exhaustionLevel = 0.0F;
        }
    }

    @Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;heal(F)V"))
    private void erinium$naturalRegen(Player player, float amount) {
        if (!PlayerStateRules.refusesRegen(player)) {
            player.heal(amount);
        }
    }
}
