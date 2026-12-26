package fr.eriniumgroup.roleplay.character.client;

import com.mojang.blaze3d.platform.NativeImage;
import fr.eriniumgroup.roleplay.character.appearance.SkinComposer;
import fr.eriniumgroup.roleplay.core.Reference;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;

/**
 * Les images des ressources du mod, lues en tableaux ARGB (apparence et vêtements), les dernières gardées en mémoire.
 * Appelable de plusieurs fils.
 */
public final class Images {

    /** Les images lues restent en mémoire jusqu'à ce total : de quoi recomposer vite sans garder tous les packs. */
    private static final long MAX_BYTES = 192L << 20;

    /** La moins récemment utilisée en tête. */
    private static final LinkedHashMap<String, SkinComposer.Pixels> CACHE = new LinkedHashMap<>(16, 0.75f, true);
    private static long bytes;

    private Images() {
    }

    /**
     * Les pixels d'une ressource, {@code null} si elle n'existe pas.
     *
     * @param path chemin de classe, depuis la racine
     * @param crop ne garder que le rectangle peint (un calque de skin), et non l'image entière
     */
    @Nullable
    public static SkinComposer.Pixels read(String path, boolean crop) {
        String key = crop ? path + "#crop" : path;
        SkinComposer.Pixels cached = remembered(key);
        if (cached != null) {
            return cached;
        }
        try (InputStream in = Images.class.getResourceAsStream(path)) {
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
                remember(key, pixels);
                return pixels;
            }
        } catch (IOException e) {
            Reference.LOGGER.error("Image du mod illisible : {}", path, e);
            return null;
        }
    }

    public static SkinComposer.Pixels required(String path, boolean crop) {
        SkinComposer.Pixels pixels = read(path, crop);
        if (pixels == null) {
            throw new IllegalStateException("image absente du mod : " + path);
        }
        return pixels;
    }

    /** ARGB ⇄ l'ordre de {@link NativeImage} (rouge et bleu échangés). */
    static int swap(int argb) {
        return argb & 0xFF00FF00 | argb >> 16 & 0xFF | (argb & 0xFF) << 16;
    }

    /** Une image carrée à envoyer à la carte graphique. */
    public static NativeImage nativeImage(int[] pixels, int size) {
        NativeImage image = new NativeImage(size, size, false);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                image.setPixelRGBA(x, y, swap(pixels[y * size + x]));
            }
        }
        return image;
    }

    static void clear() {
        synchronized (CACHE) {
            CACHE.clear();
            bytes = 0;
        }
    }

    @Nullable
    private static SkinComposer.Pixels remembered(String key) {
        synchronized (CACHE) {
            return CACHE.get(key);
        }
    }

    private static void remember(String key, SkinComposer.Pixels pixels) {
        synchronized (CACHE) {
            SkinComposer.Pixels old = CACHE.put(key, pixels);
            bytes += 4L * (pixels.argb().length - (old == null ? 0 : old.argb().length));
            var eldest = CACHE.values().iterator();
            while (bytes > MAX_BYTES && CACHE.size() > 1) {
                bytes -= 4L * eldest.next().argb().length;
                eldest.remove();
            }
        }
    }
}
