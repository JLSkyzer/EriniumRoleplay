package fr.eriniumgroup.roleplay.character.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import fr.eriniumgroup.roleplay.character.appearance.Appearance;
import fr.eriniumgroup.roleplay.character.appearance.Catalog;
import fr.eriniumgroup.roleplay.character.appearance.SkinComposer;
import fr.eriniumgroup.roleplay.core.Reference;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/**
 * Les textures composées : le skin 512 × 512 d'une apparence et la texture de chaque coiffure portée. La composition se
 * fait hors du fil de rendu, l'envoi à la carte graphique sur le fil de rendu, avec des mipmaps (étude
 * {@code docs/etudes/skin-512.md}). Celles qu'on ne voit plus sont libérées.
 */
public final class AppearanceTextures {

    private static final int TARGET_TEXTURES = 96;
    /** Une texture dessinée depuis moins longtemps que cela n'est jamais libérée. */
    private static final long KEEP_NANOS = 5_000_000_000L;
    private static final int MIP_LEVELS = 3;
    /** Un mébioctet par image : de quoi recomposer vite sans garder tout le pack en mémoire. */
    private static final int MAX_IMAGES = 64;

    /** Touché sur le fil de rendu seulement. */
    private static final RecentCache<Object, ResourceLocation> READY = new RecentCache<>(TARGET_TEXTURES, KEEP_NANOS,
            id -> Minecraft.getInstance().getTextureManager().release(id));
    private static final Map<Object, Boolean> PENDING = new HashMap<>();
    /** Les dernières images lues dans les ressources du mod. */
    private static final Map<String, int[]> IMAGES = Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, int[]> eldest) {
            return size() > MAX_IMAGES;
        }
    });
    private static int next;

    private record HairKey(String id, String color, int gray, String streaks) {
    }

    private AppearanceTextures() {
    }

    /** Le skin d'une apparence, {@code null} tant qu'il se compose. */
    @Nullable
    public static ResourceLocation skin(Appearance a) {
        return get(a, () -> {
            Catalog catalog = Catalog.get();
            List<int[]> overlays = new ArrayList<>();
            for (String hair : new String[]{a.hair(), a.beard(), a.mustache()}) {
                if (!hair.isEmpty()) {
                    int[] shadow = image("hair/" + hair + "/skin_shadow.png");
                    if (shadow != null) {
                        overlays.add(shadow);
                    }
                }
            }
            return SkinComposer.skin(catalog, a, file -> required(file + ".png"), overlays);
        });
    }

    /** La texture d'une coiffure de cette apparence, {@code null} tant qu'elle se compose. */
    @Nullable
    public static ResourceLocation hair(String id, Appearance a) {
        return get(new HairKey(id, a.hairColor(), a.gray(), a.streaks()),
                () -> SkinComposer.hair(required("hair/" + id + "/base.png"), required("hair/" + id + "/zones.png"), a));
    }

    private static ResourceLocation get(Object key, Supplier<int[]> compose) {
        ResourceLocation ready = READY.get(key, System.nanoTime());
        if (ready != null) {
            return ready;
        }
        if (PENDING.putIfAbsent(key, true) == null) {
            CompletableFuture.supplyAsync(compose, Util.backgroundExecutor()).whenCompleteAsync((pixels, failure) -> {
                if (failure != null) {
                    // La clé reste en attente : on ne recommence pas à chaque image.
                    Reference.LOGGER.error("Apparence impossible à composer : {}", key, failure);
                    return;
                }
                PENDING.remove(key);
                READY.put(key, upload(pixels), System.nanoTime());
            }, Minecraft.getInstance());
        }
        return null;
    }

    private static ResourceLocation upload(int[] pixels) {
        NativeImage image = new NativeImage(SkinComposer.SIZE, SkinComposer.SIZE, false);
        for (int y = 0; y < SkinComposer.SIZE; y++) {
            for (int x = 0; x < SkinComposer.SIZE; x++) {
                image.setPixelRGBA(x, y, swap(pixels[y * SkinComposer.SIZE + x]));
            }
        }
        DynamicTexture texture = new Mipmapped(image);
        ResourceLocation id = Reference.id("appearance/" + next++);
        Minecraft.getInstance().getTextureManager().register(id, texture);
        RenderSystem.bindTexture(texture.getId());
        TextureUtil.prepareImage(NativeImage.InternalGlFormat.RGBA, texture.getId(), MIP_LEVELS,
                SkinComposer.SIZE, SkinComposer.SIZE);
        texture.upload();
        GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, MIP_LEVELS);
        texture.setFilter(false, true);
        return id;
    }

    /**
     * Les types de rendu des entités reposent leur filtre à chaque liaison, ce qui éteindrait les mipmaps : cette
     * texture garde le sien (lissée de loin, nette de près).
     */
    private static final class Mipmapped extends DynamicTexture {
        private Mipmapped(NativeImage image) {
            super(image);
        }

        @Override
        public void setFilter(boolean blur, boolean mipmap) {
            bind();
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        }
    }

    /** Au départ d'un serveur : tout ce qui a été composé est rendu. */
    static void clear() {
        READY.clear();
        PENDING.clear();
        IMAGES.clear();
    }

    /** ARGB ⇄ l'ordre de {@link NativeImage} (rouge et bleu échangés). */
    private static int swap(int argb) {
        return argb & 0xFF00FF00 | argb >> 16 & 0xFF | (argb & 0xFF) << 16;
    }

    private static int[] required(String file) {
        int[] pixels = image(file);
        if (pixels == null) {
            throw new IllegalStateException("ressource d'apparence absente : " + file);
        }
        return pixels;
    }

    /** Les pixels ARGB d'une ressource, {@code null} si elle n'existe pas. */
    @Nullable
    private static int[] image(String file) {
        int[] cached = IMAGES.get(file);
        if (cached != null) {
            return cached;
        }
        try (InputStream in = Catalog.class.getResourceAsStream(Catalog.ROOT + file)) {
            if (in == null) {
                return null;
            }
            try (NativeImage image = NativeImage.read(in)) {
                int[] pixels = new int[image.getWidth() * image.getHeight()];
                for (int y = 0; y < image.getHeight(); y++) {
                    for (int x = 0; x < image.getWidth(); x++) {
                        pixels[y * image.getWidth() + x] = swap(image.getPixelRGBA(x, y));
                    }
                }
                IMAGES.put(file, pixels);
                return pixels;
            }
        } catch (IOException e) {
            Reference.LOGGER.error("Ressource d'apparence illisible : {}", file, e);
            return null;
        }
    }
}
