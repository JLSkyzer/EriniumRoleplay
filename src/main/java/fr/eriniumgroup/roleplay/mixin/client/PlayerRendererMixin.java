package fr.eriniumgroup.roleplay.mixin.client;

import fr.eriniumgroup.roleplay.core.Reference;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Mixin : masque la seconde couche (chapeau, veste, manches, jambes) des skins composés par le mod. Aucun calque ne la
 * peint, mais la disposition d'un skin colle ses faces à celles de la peau : le lissage et les mipmaps y faisaient
 * déborder la peau, en traits fins autour du corps. {@code RenderPlayerEvent.Pre} ne couvrirait pas la main vue à la
 * première personne, qui passe aussi par {@code setModelProperties}.
 */
@Mixin(PlayerRenderer.class)
public abstract class PlayerRendererMixin {

    @Inject(method = "setModelProperties", at = @At("TAIL"))
    private void erinium$emptyOverlay(AbstractClientPlayer player, CallbackInfo ci) {
        if (Reference.MOD_ID.equals(player.getSkinTextureLocation().getNamespace())) {
            PlayerModel<AbstractClientPlayer> model = ((PlayerRenderer) (Object) this).getModel();
            model.hat.visible = false;
            model.jacket.visible = false;
            model.leftSleeve.visible = false;
            model.rightSleeve.visible = false;
            model.leftPants.visible = false;
            model.rightPants.visible = false;
        }
    }
}
