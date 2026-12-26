package fr.eriniumgroup.roleplay.character.appearance;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Compose les images d'une apparence, sans rien de Minecraft : des tableaux de pixels ARGB, alpha non prémultiplié. Le
 * skin est la pile des calques du catalogue ({@link #SIZE}) ; une coiffure est sa texture de gris teintée d'après ses
 * zones ({@link #HAIR_SIZE}).
 */
public final class SkinComposer {

    /** Côté du skin : le visage en occupe 256 × 256, assez pour un gros plan sans texels visibles. */
    public static final int SIZE = 2048;
    /** Côté de l'atlas d'une coiffure : 32 texels par unité de modèle, le même grain que la peau. */
    public static final int HAIR_SIZE = 2048;
    /** Couleur vers laquelle les cheveux grisonnent. */
    private static final String SILVER = "#a7a6ac";
    private static final double SILVER_SHARE = 0.7;
    /** Le bas du buste sur le skin : lignes 28 à 32 et colonnes 16 à 40 d'un skin de 64, toutes les faces. */
    private static final int WAIST_X = 16 * SIZE / 64;
    private static final int WAIST_Y = 28 * SIZE / 64;
    private static final int WAIST_WIDTH = 24 * SIZE / 64;
    private static final int WAIST_HEIGHT = 4 * SIZE / 64;

    private SkinComposer() {
    }

    /** Le rectangle peint d'un calque, à sa place dans l'image : en haute définition, garder le vide coûterait cher. */
    public record Pixels(int x, int y, int width, int height, int[] argb) {

        /** @param full une image de {@code size} de côté */
        public static Pixels crop(int[] full, int size) {
            int left = size, top = full.length / size, right = -1, bottom = -1;
            for (int i = 0; i < full.length; i++) {
                if (full[i] >>> 24 != 0) {
                    left = Math.min(left, i % size);
                    right = Math.max(right, i % size);
                    top = Math.min(top, i / size);
                    bottom = i / size;
                }
            }
            if (right < 0) {
                return new Pixels(0, 0, 0, 0, new int[0]);
            }
            int width = right - left + 1, height = bottom - top + 1;
            int[] argb = new int[width * height];
            for (int row = 0; row < height; row++) {
                System.arraycopy(full, (top + row) * size + left, argb, row * width, width);
            }
            return new Pixels(left, top, width, height, argb);
        }
    }

    /**
     * Ce que les vêtements changent au skin : sous-vêtements non posés, ou seulement ceux du bas du buste (sous un
     * pantalon ou une jupe), puis les calques peints des pièces, dans l'ordre.
     */
    public record Clothes(boolean noUnderwear, boolean bareWaist, List<Pixels> layers) {
        public static final Clothes NONE = new Clothes(false, false, List.of());
    }

    /**
     * Le skin d'une apparence habillée.
     *
     * @param images   l'image d'un calque d'après son nom ({@link Catalog.Layer#file()})
     * @param overlays calques posés en dernier, après les vêtements, sans teinte : l'ombre des coiffures sur la peau
     */
    public static int[] skin(Catalog catalog, Appearance a, Function<String, Pixels> images, Clothes clothes,
                             List<Pixels> overlays) {
        int[] out = new int[SIZE * SIZE];
        for (String category : catalog.order()) {
            boolean underwear = "underwear".equals(category);
            if (underwear && clothes.noUnderwear()) {
                continue;
            }
            // Sous un pantalon, le bas du buste garde ce qu'il y avait avant les sous-vêtements.
            int[] waist = underwear && clothes.bareWaist() ? waist(out) : null;
            for (Catalog.Layer layer : layers(catalog, a, category)) {
                int[] table = "fixed".equals(layer.tint()) ? null : TintRamp.table(layer.tint(), a);
                over(out, SIZE, images.apply(layer.file()), table);
            }
            if (waist != null) {
                restoreWaist(out, waist);
            }
        }
        clothes.layers().forEach(layer -> over(out, SIZE, layer, null));
        overlays.forEach(overlay -> over(out, SIZE, overlay, null));
        return out;
    }

    /**
     * @param images    l'image d'un calque d'après son nom ({@link Catalog.Layer#file()})
     * @param overlays  calques posés en dernier sans teinte : l'ombre des coiffures sur la peau
     */
    public static int[] skin(Catalog catalog, Appearance a, Function<String, Pixels> images, List<Pixels> overlays) {
        return skin(catalog, a, images, Clothes.NONE, overlays);
    }

    private static int[] waist(int[] skin) {
        int[] saved = new int[WAIST_WIDTH * WAIST_HEIGHT];
        for (int row = 0; row < WAIST_HEIGHT; row++) {
            System.arraycopy(skin, (WAIST_Y + row) * SIZE + WAIST_X, saved, row * WAIST_WIDTH, WAIST_WIDTH);
        }
        return saved;
    }

    private static void restoreWaist(int[] skin, int[] saved) {
        for (int row = 0; row < WAIST_HEIGHT; row++) {
            System.arraycopy(saved, row * WAIST_WIDTH, skin, (WAIST_Y + row) * SIZE + WAIST_X, WAIST_WIDTH);
        }
    }

    /** L'ombre d'une pièce sur la peau : du noir, avec pour alpha l'image de gris agrandie. */
    public static int[] shadow(int[] gray, int from, int size) {
        int[] out = new int[size * size];
        over(out, size, shadowLayer(gray, from, size), null);
        return out;
    }

    /**
     * La même, réduite à son rectangle peint.
     *
     * @param gray une image de {@code from} de côté, le gris dans l'octet de poids faible
     * @param size côté voulu, un multiple de {@code from} ; agrandissement bilinéaire, comme celui du pack
     */
    public static Pixels shadowLayer(int[] gray, int from, int size) {
        int left = from, top = from, right = -1, bottom = -1;
        for (int i = 0; i < from * from; i++) {
            if ((gray[i] & 0xFF) != 0) {
                left = Math.min(left, i % from);
                right = Math.max(right, i % from);
                top = Math.min(top, i / from);
                bottom = i / from;
            }
        }
        if (right < 0) {
            return new Pixels(0, 0, 0, 0, new int[0]);
        }
        // Un texel d'origine de marge de chaque côté : le lissage déborde d'autant.
        int scale = size / from;
        int x0 = Math.max(0, left - 1) * scale, y0 = Math.max(0, top - 1) * scale;
        int width = Math.min(from, right + 2) * scale - x0, height = Math.min(from, bottom + 2) * scale - y0;
        int[] argb = new int[width * height];
        for (int row = 0; row < height; row++) {
            double y = Math.max(0, Math.min(from - 1, (y0 + row + .5) / scale - .5));
            int above = (int) y, below = Math.min(from - 1, above + 1);
            double fy = y - above;
            for (int column = 0; column < width; column++) {
                double x = Math.max(0, Math.min(from - 1, (x0 + column + .5) / scale - .5));
                int before = (int) x, after = Math.min(from - 1, before + 1);
                double fx = x - before;
                double value = (gray[above * from + before] & 0xFF) * (1 - fx) * (1 - fy)
                        + (gray[above * from + after] & 0xFF) * fx * (1 - fy)
                        + (gray[below * from + before] & 0xFF) * (1 - fx) * fy
                        + (gray[below * from + after] & 0xFF) * fx * fy;
                argb[row * width + column] = (int) (value + .5) << 24;
            }
        }
        return new Pixels(x0, y0, width, height, argb);
    }

    /** Les calques d'une apparence, dans l'ordre de pose : chaque catégorie, puis chaque détail activé. */
    public static List<Catalog.Layer> layers(Catalog catalog, Appearance a) {
        List<Catalog.Layer> layers = new ArrayList<>();
        for (String category : catalog.order()) {
            layers.addAll(layers(catalog, a, category));
        }
        return layers;
    }

    private static List<Catalog.Layer> layers(Catalog catalog, Appearance a, String category) {
        List<String> chosen = switch (category) {
            case "body" -> List.of(a.body());
            case "underwear" -> List.of(a.underwear());
            case "eyes" -> List.of(a.eyes());
            case "nose" -> List.of(a.nose());
            case "mouth" -> List.of(a.mouth());
            case "brows" -> List.of(a.brows());
            case "details" -> a.details();
            default -> List.of();
        };
        List<Catalog.Layer> layers = new ArrayList<>();
        for (Catalog.Option option : catalog.options(category)) {
            if (chosen.contains(option.id())) {
                layers.addAll(option.layers().getOrDefault(a.sex(), List.of()));
            }
        }
        return layers;
    }

    /**
     * La texture d'une coiffure. {@code zones} : rouge = zone, vert = seuil de grisonnement de la tuile (0 : jamais),
     * bleu = mèche (non nul). {@code base} : la luminance en rouge, l'alpha découpe les pointes.
     */
    public static int[] hair(int[] base, int[] zones, Appearance a) {
        int[] color = TintRamp.hair(a.hairColor());
        int[] silver = a.gray() > 0 ? TintRamp.ramp(silvered(TintRamp.rgb(a.hairColor())), TintRamp.HAIR) : null;
        int[] streaks = a.streaks().isEmpty() ? null : TintRamp.hair(a.streaks());
        int[] out = new int[base.length];
        for (int i = 0; i < base.length; i++) {
            int alpha = base[i] & 0xFF000000;
            if (alpha == 0) {
                continue;
            }
            int gray = base[i] >> 16 & 0xFF;
            int level = zones[i] >> 8 & 0xFF;
            int[] table = color;
            if (streaks != null && (zones[i] & 0xFF) != 0) {
                table = streaks;
            }
            if (silver != null && level != 0 && a.gray() * 255 > level * 100) {
                table = silver;
            }
            out[i] = alpha | table[gray];
        }
        return out;
    }

    /**
     * Divise l'alpha d'une coiffure par cinq. Les types de rendu des entités ne retirent un texel que sous 0,1 : lissés,
     * les cheveux s'épaississaient de loin, et le rasé devenait un casque. La coupe se fait ainsi à moitié couvert.
     */
    public static void cutAtHalf(int[] image) {
        for (int i = 0; i < image.length; i++) {
            image[i] = (image[i] >>> 24) / 5 << 24 | image[i] & 0xFFFFFF;
        }
    }

    /** La couleur d'un cheveu gris : surtout argentée, avec un reste de la sienne ; en blanc pur, les mèches rayent. */
    private static int silvered(int color) {
        int silver = TintRamp.rgb(SILVER), mixed = 0;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int from = color >> shift & 0xFF, to = silver >> shift & 0xFF;
            mixed |= (int) Math.round(from + (to - from) * SILVER_SHARE) << shift;
        }
        return mixed;
    }

    /** Pose {@code layer} sur {@code out} (« source-over »), après teinte par sa luminance si une table est donnée. */
    public static void over(int[] out, int size, Pixels layer, int[] table) {
        for (int row = 0; row < layer.height(); row++) {
            int from = row * layer.width(), at = (layer.y() + row) * size + layer.x();
            for (int column = 0; column < layer.width(); column++) {
                blend(out, at + column, layer.argb()[from + column], table);
            }
        }
    }

    private static void blend(int[] out, int i, int top, int[] table) {
        int alpha = top >>> 24;
        if (alpha == 0) {
            return;
        }
        int rgb = table == null ? top & 0xFFFFFF : table[top >> 16 & 0xFF];
        int below = out[i];
        int belowAlpha = below >>> 24;
        if (alpha == 255 || belowAlpha == 0) {
            out[i] = alpha << 24 | rgb;
            return;
        }
        int rest = belowAlpha * (255 - alpha) / 255;
        int total = alpha + rest;
        int r = ((rgb >> 16 & 0xFF) * alpha + (below >> 16 & 0xFF) * rest + total / 2) / total;
        int g = ((rgb >> 8 & 0xFF) * alpha + (below >> 8 & 0xFF) * rest + total / 2) / total;
        int b = ((rgb & 0xFF) * alpha + (below & 0xFF) * rest + total / 2) / total;
        out[i] = total << 24 | r << 16 | g << 8 | b;
    }

    /** L'image {@code factor} fois plus petite de côté : chaque texel est la moyenne de son carré, le vide ne pèse pas. */
    public static int[] shrink(int[] image, int size, int factor) {
        int small = size / factor, area = factor * factor;
        int[] out = new int[small * small];
        for (int y = 0; y < small; y++) {
            for (int x = 0; x < small; x++) {
                int alpha = 0, r = 0, g = 0, b = 0;
                for (int row = 0; row < factor; row++) {
                    int at = (y * factor + row) * size + x * factor;
                    for (int i = at; i < at + factor; i++) {
                        int pixel = image[i], weight = pixel >>> 24;
                        alpha += weight;
                        r += (pixel >> 16 & 0xFF) * weight;
                        g += (pixel >> 8 & 0xFF) * weight;
                        b += (pixel & 0xFF) * weight;
                    }
                }
                if (alpha > 0) {
                    out[y * small + x] = (alpha + area / 2) / area << 24 | (r + alpha / 2) / alpha << 16
                            | (g + alpha / 2) / alpha << 8 | (b + alpha / 2) / alpha;
                }
            }
        }
        return out;
    }

    /**
     * Prolonge la couleur de la peinture dans les texels vides qui la touchent, sur {@code radius} texels, en les
     * laissant transparents : sans cela, le lissage et les mipmaps mêlent du noir aux bords des faces.
     */
    public static void bleed(int[] image, int size, int radius) {
        int[] frontier = new int[image.length];
        int count = 0;
        boolean[] painted = new boolean[image.length];
        for (int i = 0; i < image.length; i++) {
            if (image[i] >>> 24 != 0) {
                painted[i] = true;
                frontier[count++] = i;
            }
        }
        int[] next = new int[image.length];
        for (int step = 0; step < radius && count > 0; step++) {
            int found = 0;
            for (int n = 0; n < count; n++) {
                int i = frontier[n], x = i % size;
                int colour = image[i] & 0xFFFFFF;
                int[] around = {x > 0 ? i - 1 : -1, x < size - 1 ? i + 1 : -1, i - size, i + size};
                for (int other : around) {
                    if (other >= 0 && other < image.length && !painted[other]) {
                        painted[other] = true;
                        image[other] = colour;
                        next[found++] = other;
                    }
                }
            }
            int[] swap = frontier;
            frontier = next;
            next = swap;
            count = found;
        }
    }
}
