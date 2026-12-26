package fr.eriniumgroup.roleplay.mixin.client;

import fr.eriniumgroup.roleplay.character.clothing.client.ClothingLayer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Mixin : une jupe raccourcit le pas et joint les genoux de qui est assis. Les angles des jambes sont fixés par
 * {@code setupAnim}, lu ensuite par le corps, les bottes d'armure et les volumes ; aucun événement Forge ne passe entre
 * les deux.
 */
@Mixin(PlayerModel.class)
public abstract class PlayerModelMixin {

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void erinium$skirtLegs(LivingEntity entity, float limbSwing, float limbSwingAmount, float age,
                                   float headYaw, float headPitch, CallbackInfo ci) {
        if (entity instanceof AbstractClientPlayer player) {
            ClothingLayer.fitLegs((PlayerModel<?>) (Object) this, player);
        }
    }
}
