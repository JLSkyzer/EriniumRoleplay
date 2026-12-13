package fr.eriniumgroup.roleplay.dev.mixin;

import fr.eriniumgroup.roleplay.dev.ProbeConfig;
import net.minecraft.client.KeyboardHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Developpement seulement. Pendant un banc, le jeu n'ecoute pas non plus le clavier de la machine. */
@Mixin(value = KeyboardHandler.class, remap = false)
public abstract class BancSansClavierMixin {

    @Inject(method = {"keyPress", "charTyped"}, at = @At("HEAD"), cancellable = true, remap = false,
            require = 2)
    private void erinium$sourd(CallbackInfo ci) {
        if (ProbeConfig.discret()) {
            ci.cancel();
        }
    }
}
