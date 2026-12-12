package fr.eriniumgroup.roleplay.dev.mixin;

import fr.eriniumgroup.roleplay.dev.ProbeConfig;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Developpement seulement (jamais dans le jar livre). Minecraft plafonne a 60 images par seconde tant qu'aucun monde
 * n'est charge (ecran titre) : le banc de cadence des pages MCEF ne pourrait pas distinguer « 60 atteint » de
 * « le jeu est plafonne a 60 ». Le plafond est donc leve, et seulement pour le lancement du banc.
 */
@Mixin(value = Minecraft.class, remap = false)
public abstract class FramerateLimitMixin {

    @Inject(method = "getFramerateLimit", at = @At("HEAD"), cancellable = true, remap = false)
    private void erinium$sansPlafond(CallbackInfoReturnable<Integer> cir) {
        if (ProbeConfig.actif()) {
            // 260 = « illimite » dans les options du jeu : RenderSystem.limitDisplayFPS n'attend plus.
            cir.setReturnValue(260);
        }
    }
}
