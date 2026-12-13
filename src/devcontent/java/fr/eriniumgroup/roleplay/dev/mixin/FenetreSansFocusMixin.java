package fr.eriniumgroup.roleplay.dev.mixin;

import com.mojang.blaze3d.platform.Window;
import fr.eriniumgroup.roleplay.dev.FenetreSecondEcran;
import fr.eriniumgroup.roleplay.dev.ProbeConfig;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Developpement seulement. Une fenetre de jeu lancee par un agent ne doit jamais prendre le premier plan : elle est
 * creee cachee et sans focus, placee sur le second ecran puis montree sans etre activee. Meme technique que les bancs
 * des projets voisins (OneForAllSurvival, AXION), qui ont deja perdu des saisies de Killian sans elle.
 */
@Mixin(value = Window.class, remap = false)
public abstract class FenetreSansFocusMixin {

    @Shadow
    @Final
    private long window;

    @Redirect(method = "<init>", remap = false,
            at = @At(value = "INVOKE", target = "Lorg/lwjgl/glfw/GLFW;glfwDefaultWindowHints()V", remap = false))
    private void erinium$sansFocus() {
        GLFW.glfwDefaultWindowHints();
        if (ProbeConfig.discret()) {
            GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
            GLFW.glfwWindowHint(GLFW.GLFW_FOCUSED, GLFW.GLFW_FALSE);
            GLFW.glfwWindowHint(GLFW.GLFW_FOCUS_ON_SHOW, GLFW.GLFW_FALSE);
        }
    }

    @Inject(method = "<init>", at = @At("RETURN"), remap = false)
    private void erinium$montrer(CallbackInfo ci) {
        if (ProbeConfig.discret()) {
            FenetreSecondEcran.montrer(window);
        }
    }
}
