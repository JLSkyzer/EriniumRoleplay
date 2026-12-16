package fr.eriniumgroup.roleplay.mixin.auth;

import fr.eriniumgroup.roleplay.auth.AuthFeature;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Mixin : une session gelée ne doit déclencher ni plaque de pression ni fil-piège. Forge n'a aucun événement pour cela,
 * et le seul moyen vanilla (le mode spectateur, l'invulnérabilité) écrirait un état dans les données du joueur : un arrêt
 * brutal le sauverait chez le vrai propriétaire du pseudo. {@code isIgnoringBlockTriggers} est exactement la question que
 * posent plaques et fils à chaque entité : y répondre « oui » ne change rien d'autre et ne s'écrit nulle part.
 */
@Mixin(Entity.class)
public abstract class EntityTriggerMixin {

    @Inject(method = "isIgnoringBlockTriggers", at = @At("HEAD"), cancellable = true)
    private void erinium$frozenTriggersNothing(CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof ServerPlayer player && AuthFeature.frozen(player)) {
            cir.setReturnValue(true);
        }
    }
}
