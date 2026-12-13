package fr.eriniumgroup.roleplay.mixin.protection;

import fr.eriniumgroup.roleplay.protection.logic.PlayerStateRules;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Mixin : même raison que {@link FoodDataMixin}, pour la vie rendue en difficulté paisible. */
@Mixin(Player.class)
public abstract class PeacefulRegenMixin {

    @Redirect(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;heal(F)V"))
    private void erinium$peacefulRegen(Player player, float amount) {
        if (!PlayerStateRules.refusesRegen(player)) {
            player.heal(amount);
        }
    }
}
