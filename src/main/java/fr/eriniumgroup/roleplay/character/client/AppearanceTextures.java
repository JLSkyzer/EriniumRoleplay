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
import net.minecraft.world.entity.player.Player;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/**
 * Les textures composées : le skin d'une apparence, en haute définition pour ce qu'on voit de près et en version légère
 * pour les joueurs éloignés, et de même la texture de chaque coiffure portée. La composition se fait hors du fil de rendu,
 * l'envoi à la carte graphique sur le fil de rendu, avec des mipmaps. Celles qu'on ne voit plus sont libérées.
 */
public final class AppearanceTextures {

    /** Une nette pèse 22 Mio sur la carte graphique, une légère 1,4 Mio : skin comme coiffure. */
    private static final int TARGET_SHARP = 12;
    private static final int TARGET_SHARP_HAIR = 24;
    private static final int TARGET_LIGHT = 192;
    /** Une texture dessinée depuis moins longtemps que cela n'est jamais libérée. */
    private static final long KEEP_NANOS = 5_000_000_000L;
    /** En deçà, en blocs depuis la caméra, un joueur a son skin et ses coiffures en haute définition. */
    private static final double SHARP_DISTANCE = 10;
    private static final int LIGHT_FACTOR = 4;
    private static final int SHARP_MIPS = 5;
    private static final int LIGHT_MIPS = 3;
    /** Sur combien de texels nets la couleur est prolongée autour de la peinture. */
    private static final int MARGIN = 16;
    /** Les calques lus restent en mémoire jusqu'à ce total : de quoi recomposer vite sans garder tout le pack. */
    private static final long MAX_IMAGE_BYTES = 192L << 20;

    /** Touchés sur le fil de rendu seulement. */
    private static final RecentCache<Object, ResourceLocation> SHARP = cache(TARGET_SHARP);
    private static final RecentCache<Object, ResourceLocation> SHARP_HAIR = cache(TARGET_SHARP_HAIR);
    private static final RecentCache<Object, ResourceLocation> LIGHT = cache(TARGET_LIGHT);
    private static final Map<Object, Boolean> PENDING = new HashMap<>();
    /** Les dernières images lues dans les ressources du mod, la moins récemment utilisée en tête. */
    private static final LinkedHashMap<String, SkinComposer.Pixels> IMAGES = new LinkedHashMap<>(16, 0.75f, true);
    private static long imageBytes;
    private static int next;

    private record HairKey(String id, String color, int gray, String streaks, boolean sharp) {
    }

    private record SkinKey(Appearance appearance, boolean sharp) {
    }

    private AppearanceTextures() {
    }

    private static RecentCache<Object, ResourceLocation> cache(int target) {
        return new RecentCache<>(target, KEEP_NANOS, id -> Minecraft.getInstance().getTextureManager().release(id));
    }

    /** Le skin en haute définition (éditeur, carte, portraits), {@code null} tant qu'il se compose. */
    @Nullable
    public static ResourceLocation skin(Appearance a) {
        return get(SHARP, new SkinKey(a, true), () -> skinImage(a, 1), SHARP_MIPS);
    }

    /** Le skin d'un joueur du monde : net s'il est proche, léger sinon ; l'autre version fait patienter. */
    @Nullable
    public static ResourceLocation skin(UUID player, Appearance a) {
        if (near(player)) {
            ResourceLocation sharp = skin(a);
            return sharp != null ? sharp : LIGHT.get(new SkinKey(a, false), System.nanoTime());
        }
        ResourceLocation light = get(LIGHT, new SkinKey(a, false), () -> skinImage(a, LIGHT_FACTOR), LIGHT_MIPS);
        return light != null ? light : SHARP.get(new SkinKey(a, true), System.nanoTime());
    }

    /** La texture d'une coiffure en haute définition (portraits), {@code null} tant qu'elle se compose. */
    @Nullable
    public static ResourceLocation hair(String id, Appearance a) {
        return get(SHARP_HAIR, hairKey(id, a, true), () -> hairImage(id, a, 1), SHARP_MIPS);
    }

    /** La coiffure d'un joueur du monde : nette s'il est proche, légère sinon ; l'autre version fait patienter. */
    @Nullable
    public static ResourceLocation hair(UUID player, String id, Appearance a) {
        if (near(player)) {
            ResourceLocation sharp = hair(id, a);
            return sharp != null ? sharp : LIGHT.get(hairKey(id, a, false), System.nanoTime());
        }
        ResourceLocation light = get(LIGHT, hairKey(id, a, false), () -> hairImage(id, a, LIGHT_FACTOR), LIGHT_MIPS);
        return light != null ? light : SHARP_HAIR.get(hairKey(id, a, true), System.nanoTime());
    }

    private static HairKey hairKey(String id, Appearance a, boolean sharp) {
        return new HairKey(id, a.hairColor(), a.gray(), a.streaks(), sharp);
    }

    private static boolean near(UUID player) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return false;
        }
        Player entity = minecraft.level.getPlayerByUUID(player);
        return entity != null && (entity == minecraft.player || entity.distanceToSqr(
                minecraft.gameRenderer.getMainCamera().getPosition()) < SHARP_DISTANCE * SHARP_DISTANCE);
    }

    private static NativeImage skinImage(Appearance a, int factor) {
        List<SkinComposer.Pixels> overlays = new ArrayList<>();
        for (String hair : new String[]{a.hair(), a.beard(), a.mustache()}) {
            if (!hair.isEmpty()) {
                SkinComposer.Pixels shadow = image("hair/" + hair + "/skin_shadow.png", true);
                if (shadow != null) {
                    overlays.add(shadow);
                }
            }
        }
        int[] pixels = SkinComposer.skin(Catalog.get(), a, file -> required(file + ".png", true), overlays);
        return nativeImage(reduced(pixels, SkinComposer.SIZE, factor), SkinComposer.SIZE / factor);
    }

    private static NativeImage hairImage(String id, Appearance a, int factor) {
        int[] base = required("hair/" + id + "/base.png", false).argb();
        int[] zones = required("hair/" + id + "/zones.png", false).argb();
        int[] pixels = reduced(SkinComposer.hair(base, zones, a), SkinComposer.HAIR_SIZE, factor);
        SkinComposer.cutAtHalf(pixels);
        return nativeImage(pixels, SkinComposer.HAIR_SIZE / factor);
    }

    /** Réduit l'image composée s'il le faut, puis prolonge sa couleur sous les texels vides que le lissage lira. */
    private static int[] reduced(int[] pixels, int size, int factor) {
        if (factor > 1) {
            pixels = SkinComposer.shrink(pixels, size, factor);
        }
        SkinComposer.bleed(pixels, size / factor, MARGIN / factor);
        return pixels;
    }

    private static ResourceLocation get(RecentCache<Object, ResourceLocation> cache, Object key,
                                        Supplier<NativeImage> compose, int mips) {
        ResourceLocation ready = cache.get(key, System.nanoTime());
        if (ready != null) {
            return ready;
        }
        if (PENDING.putIfAbsent(key, true) == null) {
            CompletableFuture.supplyAsync(compose, Util.backgroundExecutor()).whenCompleteAsync((image, failure) -> {
                if (failure != null) {
                    // La clé reste en attente : on ne recommence pas à chaque image.
                    Reference.LOGGER.error("Apparence impossible à composer : {}", key, failure);
                    return;
                }
                PENDING.remove(key);
                cache.put(key, upload(image, mips), System.nanoTime());
            }, Minecraft.getInstance());
        }
        return null;
    }

    private static NativeImage nativeImage(int[] pixels, int size) {
        NativeImage image = new NativeImage(size, size, false);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                image.setPixelRGBA(x, y, swap(pixels[y * size + x]));
            }
        }
        return image;
    }

    private static ResourceLocation upload(NativeImage image, int mips) {
        DynamicTexture texture = new Filtered(image);
        ResourceLocation id = Reference.id("appearance/" + next++);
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

    /** Au départ d'un serveur : tout ce qui a été composé est rendu. */
    static void clear() {
        SHARP.clear();
        SHARP_HAIR.clear();
        LIGHT.clear();
        PENDING.clear();
        synchronized (IMAGES) {
            IMAGES.clear();
            imageBytes = 0;
        }
    }

    /** ARGB ⇄ l'ordre de {@link NativeImage} (rouge et bleu échangés). */
    private static int swap(int argb) {
        return argb & 0xFF00FF00 | argb >> 16 & 0xFF | (argb & 0xFF) << 16;
    }

    private static SkinComposer.Pixels required(String file, boolean crop) {
        SkinComposer.Pixels pixels = image(file, crop);
        if (pixels == null) {
            throw new IllegalStateException("ressource d'apparence absente : " + file);
        }
        return pixels;
    }

    /**
     * Les pixels ARGB d'une ressource, {@code null} si elle n'existe pas.
     *
     * @param crop ne garder que le rectangle peint (un calque de skin), et non l'image entière (une coiffure)
     */
    @Nullable
    private static SkinComposer.Pixels image(String file, boolean crop) {
        synchronized (IMAGES) {
            SkinComposer.Pixels cached = IMAGES.get(file);
            if (cached != null) {
                return cached;
            }
        }
        try (InputStream in = Catalog.class.getResourceAsStream(Catalog.ROOT + file)) {
            if (in == null) {
                return null;
            }
            try (NativeImage image = NativeImage.read(in)) {
                int width = image.getWidth(), height = image.getHeight();
                int[] argb = new int[width * height];
                for (int y = 0; y < height; y++) {
                    for (int x = 0; x < width; x++) {
                        argb[y * width + x] = swap(image.getPixelRGBA(x, y));
                    }
                }
                SkinComposer.Pixels pixels = crop ? SkinComposer.Pixels.crop(argb, width)
                        : new SkinComposer.Pixels(0, 0, width, height, argb);
                remember(file, pixels);
                return pixels;
            }
        } catch (IOException e) {
            Reference.LOGGER.error("Ressource d'apparence illisible : {}", file, e);
            return null;
        }
    }

    private static void remember(String file, SkinComposer.Pixels pixels) {
        synchronized (IMAGES) {
            SkinComposer.Pixels old = IMAGES.put(file, pixels);
            imageBytes += 4L * (pixels.argb().length - (old == null ? 0 : old.argb().length));
            var eldest = IMAGES.values().iterator();
            while (imageBytes > MAX_IMAGE_BYTES && IMAGES.size() > 1) {
                imageBytes -= 4L * eldest.next().argb().length;
                eldest.remove();
            }
        }
    }
}
