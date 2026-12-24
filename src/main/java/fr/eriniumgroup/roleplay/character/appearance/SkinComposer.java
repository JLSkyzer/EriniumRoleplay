package fr.eriniumgroup.roleplay.character.appearance;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Compose les images d'une apparence, sans rien de Minecraft : des tableaux de pixels ARGB de 512 × 512, alpha non
 * prémultiplié. Le skin est la pile des calques du catalogue ; une coiffure est sa texture de gris teintée d'après ses
 * zones.
 */
public final class SkinComposer {

    public static final int SIZE = 512;
    /** Couleur vers laquelle les cheveux grisonnent. */
    private static final String SILVER = "#a7a6ac";
    private static final double SILVER_SHARE = 0.7;

    private SkinComposer() {
    }

    /**
     * @param images    l'image d'un calque d'après son nom ({@link Catalog.Layer#file()})
     * @param overlays  calques posés en dernier sans teinte : l'ombre des coiffures sur la peau
     */
    public static int[] skin(Catalog catalog, Appearance a, Function<String, int[]> images, List<int[]> overlays) {
        int[] out = new int[SIZE * SIZE];
        for (Catalog.Layer layer : layers(catalog, a)) {
            int[] table = "fixed".equals(layer.tint()) ? null : TintRamp.table(layer.tint(), a);
            over(out, images.apply(layer.file()), table);
        }
        overlays.forEach(overlay -> over(out, overlay, null));
        return out;
    }

    /** Les calques d'une apparence, dans l'ordre de pose : chaque catégorie, puis chaque détail activé. */
    public static List<Catalog.Layer> layers(Catalog catalog, Appearance a) {
        List<Catalog.Layer> layers = new ArrayList<>();
        for (String category : catalog.order()) {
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
            for (Catalog.Option option : catalog.options(category)) {
                if (chosen.contains(option.id())) {
                    layers.addAll(option.layers().getOrDefault(a.sex(), List.of()));
                }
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
    static void over(int[] out, int[] layer, int[] table) {
        for (int i = 0; i < out.length; i++) {
            int top = layer[i];
            int alpha = top >>> 24;
            if (alpha == 0) {
                continue;
            }
            int rgb = table == null ? top & 0xFFFFFF : table[top >> 16 & 0xFF];
            int below = out[i];
            int belowAlpha = below >>> 24;
            if (alpha == 255 || belowAlpha == 0) {
                out[i] = alpha << 24 | rgb;
                continue;
            }
            int rest = belowAlpha * (255 - alpha) / 255;
            int total = alpha + rest;
            int r = ((rgb >> 16 & 0xFF) * alpha + (below >> 16 & 0xFF) * rest + total / 2) / total;
            int g = ((rgb >> 8 & 0xFF) * alpha + (below >> 8 & 0xFF) * rest + total / 2) / total;
            int b = ((rgb & 0xFF) * alpha + (below & 0xFF) * rest + total / 2) / total;
            out[i] = total << 24 | r << 16 | g << 8 | b;
        }
    }
}
