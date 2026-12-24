package fr.eriniumgroup.roleplay.mixin.client;

import com.mojang.authlib.GameProfile;
import fr.eriniumgroup.roleplay.character.appearance.Appearance;
import fr.eriniumgroup.roleplay.character.client.AppearanceStore;
import fr.eriniumgroup.roleplay.character.client.AppearanceTextures;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Mixin : le skin d'un joueur qui a un personnage est celui qu'il s'est fait. Aucun événement Forge ne permet de changer
 * la texture d'un joueur ; {@code PlayerInfo} est le seul point lu par le rendu du corps, de la main et de la liste des
 * joueurs (étude {@code docs/etudes/skin-512.md}). Sans personnage, rien n'est changé.
 */
@Mixin(PlayerInfo.class)
public abstract class PlayerInfoMixin {

    @Shadow
    @Final
    private GameProfile profile;

    @Inject(method = "getSkinLocation", at = @At("HEAD"), cancellable = true)
    private void erinium$skin(CallbackInfoReturnable<ResourceLocation> cir) {
        Appearance appearance = AppearanceStore.of(profile.getId());
        if (appearance != null) {
            ResourceLocation texture = AppearanceTextures.skin(profile.getId(), appearance);
            if (texture != null) {
                cir.setReturnValue(texture);
            }
        }
    }

    /** Les calques du pack sont dessinés pour le modèle classique (bras de 4 pixels). */
    @Inject(method = "getModelName", at = @At("HEAD"), cancellable = true)
    private void erinium$model(CallbackInfoReturnable<String> cir) {
        if (AppearanceStore.of(profile.getId()) != null) {
            cir.setReturnValue("default");
        }
    }
}
