package fr.eriniumgroup.roleplay.character.clothing.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.eriniumgroup.roleplay.character.clothing.ClothingCatalog;
import fr.eriniumgroup.roleplay.character.clothing.Worn;
import fr.eriniumgroup.roleplay.character.clothing.item.ClothingItem;
import fr.eriniumgroup.roleplay.core.Reference;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import javax.annotation.Nullable;

/**
 * L'objet d'un vêtement : l'icône de la pièce dans son coloris, à plat comme un objet ordinaire (modèle
 * {@code builtin/entity}). Un fichier par coloris, lu à la demande : pas d'atlas de 1300 images.
 */
public final class ClothingItemRenderer extends BlockEntityWithoutLevelRenderer {

    /** Les deux faces, à un pixel de modèle l'une de l'autre, comme l'épaisseur d'un objet plat du jeu. */
    private static final float FRONT = 8.5f / 16;
    private static final float BACK = 7.5f / 16;

    @Nullable
    private static ClothingItemRenderer instance;

    private ClothingItemRenderer(Minecraft minecraft) {
        super(minecraft.getBlockEntityRenderDispatcher(), minecraft.getEntityModels());
    }

    static ClothingItemRenderer get() {
        if (instance == null) {
            instance = new ClothingItemRenderer(Minecraft.getInstance());
        }
        return instance;
    }

    /** L'image de la pile ; le damier du jeu pour une pièce que ce client ne connaît pas. */
    private static ResourceLocation texture(ItemStack stack) {
        return ClothingItem.worn(stack)
                .flatMap(worn -> ClothingCatalog.get().piece(worn.piece())
                        .map(piece -> Reference.id(piece.iconPath(worn.variant()))))
                .orElseGet(MissingTextureAtlasSprite::getLocation);
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers,
                             int light, int overlay) {
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutout(texture(stack)));
        Matrix4f position = pose.last().pose();
        Matrix3f normal = pose.last().normal();
        // Devant : sens inverse des aiguilles vu de l'avant. Derrière : l'image retournée, comme un objet plat.
        vertex(out, position, normal, 0, 1, FRONT, 0, 0, light, overlay, 1);
        vertex(out, position, normal, 0, 0, FRONT, 0, 1, light, overlay, 1);
        vertex(out, position, normal, 1, 0, FRONT, 1, 1, light, overlay, 1);
        vertex(out, position, normal, 1, 1, FRONT, 1, 0, light, overlay, 1);
        vertex(out, position, normal, 1, 1, BACK, 1, 0, light, overlay, -1);
        vertex(out, position, normal, 1, 0, BACK, 1, 1, light, overlay, -1);
        vertex(out, position, normal, 0, 0, BACK, 0, 1, light, overlay, -1);
        vertex(out, position, normal, 0, 1, BACK, 0, 0, light, overlay, -1);
    }

    private static void vertex(VertexConsumer out, Matrix4f position, Matrix3f normal, float x, float y, float z,
                               float u, float v, int light, int overlay, int facing) {
        out.vertex(position, x, y, z).color(255, 255, 255, 255).uv(u, v).overlayCoords(overlay).uv2(light)
                .normal(normal, 0, 0, facing).endVertex();
    }
}
