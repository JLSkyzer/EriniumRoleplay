package fr.eriniumgroup.roleplay.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.eriniumgroup.roleplay.character.client.Dresser;
import fr.eriniumgroup.roleplay.character.clothing.client.ClothingLayer;
import fr.eriniumgroup.roleplay.core.Reference;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Mixin : masque la seconde couche (chapeau, veste, manches, jambes) des skins composés par le mod et de qui porte des
 * vêtements. Aucun calque ne la peint, mais la disposition d'un skin colle ses faces à celles de la peau : le lissage et
 * les mipmaps y faisaient déborder la peau, en traits fins autour du corps. {@code RenderPlayerEvent.Pre} ne couvrirait
 * pas la main vue à la première personne, qui passe aussi par {@code setModelProperties}. Il ajoute aussi à cette main
 * les manches et les gants : {@code RenderArmEvent} précède la pose du bras.
 */
@Mixin(PlayerRenderer.class)
public abstract class PlayerRendererMixin {

    @Inject(method = "setModelProperties", at = @At("TAIL"))
    private void erinium$emptyOverlay(AbstractClientPlayer player, CallbackInfo ci) {
        boolean composed = Reference.MOD_ID.equals(player.getSkinTextureLocation().getNamespace());
        Dresser.Dressed dressed = composed ? null : Dresser.of(player);
        if (composed || dressed != null && !dressed.look().layers().isEmpty()) {
            PlayerModel<AbstractClientPlayer> model = ((PlayerRenderer) (Object) this).getModel();
            model.hat.visible = false;
            model.jacket.visible = false;
            model.leftSleeve.visible = false;
            model.rightSleeve.visible = false;
            model.leftPants.visible = false;
            model.rightPants.visible = false;
        }
    }

    @Inject(method = "renderHand", at = @At("TAIL"))
    private void erinium$sleeve(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                                ModelPart arm, ModelPart sleeve, CallbackInfo ci) {
        ClothingLayer.arm(pose, buffers, light, player, arm,
                arm == ((PlayerRenderer) (Object) this).getModel().rightArm);
    }
}
