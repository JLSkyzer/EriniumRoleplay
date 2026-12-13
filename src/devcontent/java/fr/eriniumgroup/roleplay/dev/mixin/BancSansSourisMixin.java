package fr.eriniumgroup.roleplay.dev.mixin;

import fr.eriniumgroup.roleplay.dev.ProbeConfig;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Developpement seulement. Pendant un banc, le jeu n'ecoute pas la souris de la machine : la personne qui passe sur sa
 * fenetre piloterait le banc et gaterait une mesure, une capture ou un film. Il ne capture pas non plus le curseur.
 */
@Mixin(value = MouseHandler.class, remap = false)
public abstract class BancSansSourisMixin {

    @Inject(method = {"onMove", "onPress", "onScroll", "onDrop", "grabMouse"}, at = @At("HEAD"), cancellable = true,
            remap = false, require = 5)
    private void erinium$sourde(CallbackInfo ci) {
        if (ProbeConfig.discret()) {
            ci.cancel();
        }
    }
}
