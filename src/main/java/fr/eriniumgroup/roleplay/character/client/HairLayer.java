package fr.eriniumgroup.roleplay.character.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.eriniumgroup.roleplay.character.appearance.Appearance;
import fr.eriniumgroup.roleplay.character.appearance.HairModel;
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
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import javax.annotation.Nullable;

/** Dessine les cheveux, la barbe et la moustache d'un personnage sur sa tête. Un casque d'armure masque les cheveux. */
public final class HairLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {

    /** Une coiffure à dessiner : la pièce et sa texture composée. */
    record Worn(String id, ResourceLocation texture) {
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
        boolean helmet = player.getItemBySlot(EquipmentSlot.HEAD).getItem() instanceof ArmorItem;
        pose.pushPose();
        getParentModel().head.translateAndRotate(pose);
        int overlay = LivingEntityRenderer.getOverlayCoords(player, 0);
        if (!helmet) {
            draw(worn(player, 0, a.hair(), a), pose, buffers, light, overlay);
        }
        draw(worn(player, 1, a.beard(), a), pose, buffers, light, overlay);
        draw(worn(player, 2, a.mustache(), a), pose, buffers, light, overlay);
        pose.popPose();
    }

    @Nullable
    private static Appearance appearanceOf(AbstractClientPlayer player) {
        return player instanceof PortraitPlayer portrait ? portrait.appearance() : AppearanceStore.of(player.getUUID());
    }

    /** Ce que porte le joueur à cet emplacement, {@code null} s'il n'y a rien à dessiner. */
    @Nullable
    private static Worn worn(AbstractClientPlayer player, int slot, String id, Appearance a) {
        if (player instanceof PortraitPlayer portrait) {
            return portrait.worn(slot, id);
        }
        if (id.isEmpty()) {
            return null;
        }
        ResourceLocation texture = AppearanceTextures.hair(player.getUUID(), id, a);
        return texture == null ? null : new Worn(id, texture);
    }

    private static void draw(@Nullable Worn worn, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (worn == null) {
            return;
        }
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(worn.texture()));
        Matrix4f position = pose.last().pose();
        Matrix3f normal = pose.last().normal();
        for (HairModel.Quad quad : HairModel.get(worn.id())) {
            float[] c = quad.corners();
            for (int i = 0; i < 4; i++) {
                out.vertex(position, c[i * 5], c[i * 5 + 1], c[i * 5 + 2]).color(255, 255, 255, 255)
                        .uv(c[i * 5 + 3], c[i * 5 + 4]).overlayCoords(overlay).uv2(light)
                        .normal(normal, quad.nx(), quad.ny(), quad.nz()).endVertex();
            }
        }
    }
}
