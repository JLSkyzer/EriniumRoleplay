package fr.eriniumgroup.roleplay.character.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import fr.eriniumgroup.roleplay.core.Reference;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Une texture composée par le mod, sur la carte graphique, avec ses mipmaps. Les noms libérés resservent : le jeu retient
 * des types de rendu par nom de texture, ils s'accumuleraient sinon. Tout se fait sur le fil de rendu.
 */
public final class ComposedTexture {

    private static final Deque<ResourceLocation> FREE = new ArrayDeque<>();
    private static int next;

    private ComposedTexture() {
    }

    /** Envoie l'image à la carte graphique ; l'image est ensuite détruite. */
    public static ResourceLocation upload(NativeImage image, int mips) {
        DynamicTexture texture = new Filtered(image);
        ResourceLocation id = FREE.isEmpty() ? Reference.id("composed/" + next++) : FREE.pop();
        Minecraft.getInstance().getTextureManager().register(id, texture);
        RenderSystem.bindTexture(texture.getId());
        TextureUtil.prepareImage(NativeImage.InternalGlFormat.RGBA, texture.getId(), mips,
                image.getWidth(), image.getHeight());
        texture.upload();
        GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, mips);
        texture.setFilter(false, true);
        // La carte graphique a les pixels : la copie en mémoire centrale est rendue.
        texture.setPixels(null);
        return id;
    }

    public static void release(ResourceLocation id) {
        Minecraft.getInstance().getTextureManager().release(id);
        FREE.push(id);
    }

    /**
     * Les types de rendu des entités reposent leur filtre à chaque liaison, ce qui éteindrait les mipmaps : cette
     * texture garde le sien, lissé de près.
     */
    private static final class Filtered extends DynamicTexture {

        private Filtered(NativeImage image) {
            super(image);
        }

        @Override
        public void setFilter(boolean blur, boolean mipmap) {
            bind();
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        }
    }
}
