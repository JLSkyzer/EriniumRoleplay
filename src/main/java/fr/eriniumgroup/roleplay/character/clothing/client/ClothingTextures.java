package fr.eriniumgroup.roleplay.character.clothing.client;

import com.mojang.blaze3d.platform.NativeImage;
import fr.eriniumgroup.roleplay.character.appearance.SkinComposer;
import fr.eriniumgroup.roleplay.character.client.AppearanceTextures;
import fr.eriniumgroup.roleplay.character.client.Images;
import fr.eriniumgroup.roleplay.character.client.TextureCache;
import fr.eriniumgroup.roleplay.character.clothing.ClothingCatalog;
import fr.eriniumgroup.roleplay.character.clothing.look.ClothTint;
import fr.eriniumgroup.roleplay.character.clothing.look.Look;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * Les textures des volumes de vêtements, une par pièce et par coloris : nettes pour qui est proche, réduites sinon. Elles
 * se composent sur leurs propres fils : une tenue en demande une dizaine d'un coup, à laisser hors de ceux du monde.
 */
public final class ClothingTextures {

    /** Ce que les textures nettes et réduites peuvent peser sur la carte graphique avant qu'on libère, en Kio. */
    private static final int SHARP_KIB = 384 * 1024;
    private static final int LIGHT_KIB = 128 * 1024;
    private static final int SHARP_MIPS = 5;
    private static final int LIGHT_MIPS = 3;
    /** Une texture réduite ne descend pas sous ce côté, et est réduite de 4 au plus. */
    private static final int LIGHT_SIZE = 256;
    private static final int MAX_FACTOR = 4;

    private static final Executor COMPOSERS = Executors.newFixedThreadPool(2, task -> {
        Thread thread = new Thread(task, "erinium-clothing");
        thread.setDaemon(true);
        thread.setPriority(Thread.NORM_PRIORITY - 1);
        return thread;
    });

    private static final TextureCache<Key> SHARP = new TextureCache<>(SHARP_KIB, SHARP_MIPS, COMPOSERS);
    private static final TextureCache<Key> LIGHT = new TextureCache<>(LIGHT_KIB, LIGHT_MIPS, COMPOSERS);

    private record Key(String piece, List<String> colors) {
    }

    private ClothingTextures() {
    }

    /**
     * La texture d'un volume, à la qualité voulue ou, en attendant, à l'autre si elle est déjà là ; {@code null} tant
     * qu'aucune n'est prête.
     *
     * @param compose demander la composition si elle manque
     */
    @Nullable
    public static ResourceLocation get(Look.Volume volume, boolean sharp, boolean compose) {
        Key key = new Key(volume.piece().id(), volume.colors());
        TextureCache<Key> wanted = sharp ? SHARP : LIGHT;
        int factor = sharp ? 1 : Math.max(1, Math.min(MAX_FACTOR, volume.atlas() / LIGHT_SIZE));
        int side = volume.atlas() / factor;
        // Quatre octets par texel, un tiers de plus pour les réductions.
        int kib = Math.max(1, side * side / 192);
        ResourceLocation texture = compose ? wanted.get(key, kib, () -> image(volume, factor)) : wanted.peek(key);
        return texture != null ? texture : (sharp ? LIGHT : SHARP).peek(key);
    }

    private static NativeImage image(Look.Volume volume, int factor) {
        ClothingCatalog.Piece piece = volume.piece();
        SkinComposer.Pixels gray = Images.required(piece.folder() + "volume_gris.png", false);
        int[] pixels = ClothTint.compose(gray.argb(), layer(piece, "volume_zones.png"),
                layer(piece, "volume_fixe.png"), AppearanceTextures.ramps(piece, volume.colors()));
        int side = gray.width();
        if (factor > 1) {
            pixels = SkinComposer.shrink(pixels, side, factor);
            side /= factor;
        }
        SkinComposer.bleed(pixels, side, AppearanceTextures.MARGIN / factor);
        return Images.nativeImage(pixels, side);
    }

    @Nullable
    private static int[] layer(ClothingCatalog.Piece piece, String file) {
        return piece.files().contains(file) ? Images.required(piece.folder() + file, false).argb() : null;
    }

    public static boolean busy() {
        return SHARP.busy() || LIGHT.busy();
    }

    public static void clear() {
        SHARP.clear();
        LIGHT.clear();
    }
}
