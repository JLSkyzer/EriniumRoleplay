package fr.eriniumgroup.roleplay.character.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.eriniumgroup.roleplay.character.appearance.Appearance;
import fr.eriniumgroup.roleplay.character.appearance.Cuboids;
import fr.eriniumgroup.roleplay.character.appearance.HairModel;
import fr.eriniumgroup.roleplay.character.clothing.look.Look;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Dessine les cheveux, la barbe et la moustache d'un personnage sur sa tête. Un casque d'armure masque les cheveux ; un
 * chapeau les masque ou les coupe.
 */
public final class HairLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {

    /** Une coiffure à dessiner : la pièce et sa texture composée. */
    record Strand(String id, ResourceLocation texture) {
    }

    public HairLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing,
                       float limbSwingAmount, float partialTick, float age, float headYaw, float headPitch) {
        Appearance a = appearanceOf(player);
        if (a == null || player.isInvisible()) {
            return;
        }
        Dresser.Dressed dressed = Dresser.of(player);
        Look look = dressed == null ? null : dressed.look();
        boolean helmet = player.getItemBySlot(EquipmentSlot.HEAD).getItem() instanceof ArmorItem;
        pose.pushPose();
        getParentModel().head.translateAndRotate(pose);
        int overlay = LivingEntityRenderer.getOverlayCoords(player, 0);
        if (!helmet && (look == null || !look.hideHair())) {
            Strand hair = strand(player, 0, a.hair(), a);
            if (hair != null) {
                double[] cut = look == null ? null : look.hairCut();
                draw(hair.texture(), cut == null ? HairModel.get(hair.id()) : HairModel.get(hair.id(), cut[0], cut[1]),
                        pose, buffers, light, overlay);
            }
        }
        whole(strand(player, 1, a.beard(), a), pose, buffers, light, overlay);
        whole(strand(player, 2, a.mustache(), a), pose, buffers, light, overlay);
        pose.popPose();
    }

    @Nullable
    private static Appearance appearanceOf(AbstractClientPlayer player) {
        return player instanceof PortraitPlayer portrait ? portrait.appearance() : AppearanceStore.of(player.getUUID());
    }

    /** Ce que porte le joueur à cet emplacement, {@code null} s'il n'y a rien à dessiner. */
    @Nullable
    private static Strand strand(AbstractClientPlayer player, int slot, String id, Appearance a) {
        if (player instanceof PortraitPlayer portrait) {
            return portrait.strand(slot, id);
        }
        if (id.isEmpty()) {
            return null;
        }
        ResourceLocation texture = AppearanceTextures.hair(player.getUUID(), id, a);
        return texture == null ? null : new Strand(id, texture);
    }

    private static void whole(@Nullable Strand strand, PoseStack pose, MultiBufferSource buffers, int light,
                              int overlay) {
        if (strand != null) {
            draw(strand.texture(), HairModel.get(strand.id()), pose, buffers, light, overlay);
        }
    }

    private static void draw(ResourceLocation texture, List<Cuboids.Quad> quads, PoseStack pose,
                             MultiBufferSource buffers, int light, int overlay) {
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(texture));
        Quads.draw(quads, pose, out, light, overlay);
    }
}
