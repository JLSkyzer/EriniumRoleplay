package fr.eriniumgroup.roleplay.character.client;

import com.mojang.blaze3d.platform.NativeImage;
import fr.eriniumgroup.roleplay.character.appearance.Appearance;
import fr.eriniumgroup.roleplay.character.appearance.Catalog;
import fr.eriniumgroup.roleplay.character.appearance.SkinComposer;
import fr.eriniumgroup.roleplay.character.clothing.ClothingCatalog;
import fr.eriniumgroup.roleplay.character.clothing.Worn;
import fr.eriniumgroup.roleplay.character.clothing.look.ClothTint;
import fr.eriniumgroup.roleplay.character.clothing.look.Look;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Les textures d'une apparence : le skin, vêtements peints compris, en haute définition pour ce qu'on voit de près et en
 * version légère pour les joueurs éloignés, et de même la texture de chaque coiffure portée.
 */
public final class AppearanceTextures {

    /** Une nette pèse 22 Mio sur la carte graphique, une légère 1,4 Mio : skin comme coiffure. */
    private static final int TARGET_SHARP = 12;
    private static final int TARGET_SHARP_HAIR = 24;
    private static final int TARGET_LIGHT = 192;
    /** En deçà, en blocs depuis la caméra, un joueur a son skin, ses coiffures et ses vêtements en haute définition. */
    private static final double SHARP_DISTANCE = 10;
    private static final int LIGHT_FACTOR = 4;
    static final int SHARP_MIPS = 5;
    static final int LIGHT_MIPS = 3;
    /** Sur combien de texels nets la couleur est prolongée autour de la peinture. */
    public static final int MARGIN = 16;

    private static final TextureCache<SkinKey> SHARP = cache(TARGET_SHARP, SHARP_MIPS);
    private static final TextureCache<HairKey> SHARP_HAIR = cache(TARGET_SHARP_HAIR, SHARP_MIPS);
    private static final TextureCache<SkinKey> LIGHT = cache(TARGET_LIGHT, LIGHT_MIPS);
    private static final TextureCache<HairKey> LIGHT_HAIR = cache(TARGET_LIGHT, LIGHT_MIPS);

    private record HairKey(String id, String color, int gray, String streaks) {
    }

    private record SkinKey(Appearance appearance, List<Worn> worn) {
    }

    private AppearanceTextures() {
    }

    private static <K> TextureCache<K> cache(int target, int mips) {
        return new TextureCache<>(target, mips, Util.backgroundExecutor());
    }

    /**
     * Le skin d'une apparence dans une tenue, à la qualité voulue ou, en attendant, à l'autre si elle est déjà là ;
     * {@code null} tant qu'aucune n'est prête.
     *
     * @param compose demander la composition si elle manque
     */
    @Nullable
    static ResourceLocation skin(Appearance a, Look look, boolean sharp, boolean compose) {
        SkinKey key = new SkinKey(a, look.worn());
        TextureCache<SkinKey> wanted = sharp ? SHARP : LIGHT;
        ResourceLocation texture = compose
                ? wanted.get(key, 1, () -> skinImage(a, look, sharp ? 1 : LIGHT_FACTOR))
                : wanted.peek(key);
        return texture != null ? texture : (sharp ? LIGHT : SHARP).peek(key);
    }

    /** La texture d'une coiffure en haute définition (portraits), {@code null} tant qu'elle se compose. */
    @Nullable
    public static ResourceLocation hair(String id, Appearance a) {
        return SHARP_HAIR.get(hairKey(id, a), 1, () -> hairImage(id, a, 1));
    }

    /** La coiffure d'un joueur du monde : nette s'il est proche, légère sinon ; l'autre version fait patienter. */
    @Nullable
    public static ResourceLocation hair(UUID player, String id, Appearance a) {
        HairKey key = hairKey(id, a);
        if (near(player)) {
            ResourceLocation sharp = hair(id, a);
            return sharp != null ? sharp : LIGHT_HAIR.peek(key);
        }
        ResourceLocation light = LIGHT_HAIR.get(key, 1, () -> hairImage(id, a, LIGHT_FACTOR));
        return light != null ? light : SHARP_HAIR.peek(key);
    }

    private static HairKey hairKey(String id, Appearance a) {
        return new HairKey(id, a.hairColor(), a.gray(), a.streaks());
    }

    static boolean near(UUID player) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return false;
        }
        Player entity = minecraft.level.getPlayerByUUID(player);
        return entity != null && (entity == minecraft.player || entity.distanceToSqr(
                minecraft.gameRenderer.getMainCamera().getPosition()) < SHARP_DISTANCE * SHARP_DISTANCE);
    }

    private static NativeImage skinImage(Appearance a, Look look, int factor) {
        List<SkinComposer.Pixels> overlays = new ArrayList<>();
        // Des cheveux masqués par un chapeau ne portent pas d'ombre sur la peau.
        for (String hair : new String[]{look.hideHair() ? "" : a.hair(), a.beard(), a.mustache()}) {
            if (!hair.isEmpty()) {
                SkinComposer.Pixels shadow = Images.read(Catalog.ROOT + "hair/" + hair + "/skin_shadow.png", true);
                if (shadow != null) {
                    overlays.add(shadow);
                }
            }
        }
        int[] pixels = SkinComposer.skin(Catalog.get(), a, file -> Images.required(Catalog.ROOT + file + ".png", true),
                clothes(look), overlays);
        return Images.nativeImage(reduced(pixels, SkinComposer.SIZE, factor), SkinComposer.SIZE / factor);
    }

    /** Ce que la tenue peint sur la peau : pour chaque pièce son ombre, puis sa peinture teinte. */
    private static SkinComposer.Clothes clothes(Look look) {
        List<SkinComposer.Pixels> layers = new ArrayList<>();
        for (Look.Layer layer : look.layers()) {
            ClothingCatalog.Piece piece = layer.piece();
            if (piece.files().contains("peau_ombre.png")) {
                SkinComposer.Pixels gray = Images.required(piece.folder() + "peau_ombre.png", false);
                layers.add(SkinComposer.shadowLayer(gray.argb(), gray.width(), SkinComposer.SIZE));
            }
            if (piece.files().contains("peau_gris.png")) {
                layers.add(painted(piece, layer.colors()));
            }
        }
        return new SkinComposer.Clothes(look.hidesUnderwear(), look.bareWaist(), layers);
    }

    /** La peinture teinte d'une pièce sur la peau, composée sur son seul rectangle peint. */
    private static SkinComposer.Pixels painted(ClothingCatalog.Piece piece, List<String> colors) {
        SkinComposer.Pixels gray = Images.required(piece.folder() + "peau_gris.png", true);
        int[] zones = cut(piece, "peau_zones.png", gray);
        int[] fixed = cut(piece, "peau_fixe.png", gray);
        int[] pixels = ClothTint.compose(gray.argb(), zones, fixed, ramps(piece, colors));
        return new SkinComposer.Pixels(gray.x(), gray.y(), gray.width(), gray.height(), pixels);
    }

    /** Le même rectangle que {@code gray} dans une autre image de la pièce, {@code null} si elle n'en a pas. */
    @Nullable
    private static int[] cut(ClothingCatalog.Piece piece, String file, SkinComposer.Pixels gray) {
        if (!piece.files().contains(file)) {
            return null;
        }
        SkinComposer.Pixels full = Images.required(piece.folder() + file, false);
        int[] out = new int[gray.width() * gray.height()];
        for (int row = 0; row < gray.height(); row++) {
            System.arraycopy(full.argb(), (gray.y() + row) * full.width() + gray.x(), out, row * gray.width(),
                    gray.width());
        }
        return out;
    }

    /** Une table de teinte par zone de la pièce. */
    public static int[][] ramps(ClothingCatalog.Piece piece, List<String> colors) {
        int[][] ramps = new int[Math.min(colors.size(), piece.materials().size())][];
        for (int zone = 0; zone < ramps.length; zone++) {
            ramps[zone] = ClothTint.ramp(piece.materials().get(zone), colors.get(zone));
        }
        return ramps;
    }

    private static NativeImage hairImage(String id, Appearance a, int factor) {
        int[] base = Images.required(Catalog.ROOT + "hair/" + id + "/base.png", false).argb();
        int[] zones = Images.required(Catalog.ROOT + "hair/" + id + "/zones.png", false).argb();
        int[] pixels = reduced(SkinComposer.hair(base, zones, a), SkinComposer.HAIR_SIZE, factor);
        SkinComposer.cutAtHalf(pixels);
        return Images.nativeImage(pixels, SkinComposer.HAIR_SIZE / factor);
    }

    /** Réduit l'image composée s'il le faut, puis prolonge sa couleur sous les texels vides que le lissage lira. */
    private static int[] reduced(int[] pixels, int size, int factor) {
        if (factor > 1) {
            pixels = SkinComposer.shrink(pixels, size, factor);
        }
        SkinComposer.bleed(pixels, size / factor, MARGIN / factor);
        return pixels;
    }

    /** Des textures sont-elles en cours de composition ? Sert aux essais. */
    public static boolean busy() {
        return SHARP.busy() || LIGHT.busy() || SHARP_HAIR.busy() || LIGHT_HAIR.busy();
    }

    /** Au départ d'un serveur : tout ce qui a été composé est rendu. */
    static void clear() {
        SHARP.clear();
        SHARP_HAIR.clear();
        LIGHT.clear();
        LIGHT_HAIR.clear();
        Images.clear();
    }
}
