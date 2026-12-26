package fr.eriniumgroup.roleplay.character.clothing.look;

import fr.eriniumgroup.roleplay.character.appearance.TintRamp;

import javax.annotation.Nullable;
import java.util.Map;

/**
 * La teinte des vêtements ({@code teinte.py} du pack) : une image de gris, jusqu'à trois zones de couleur et de matière,
 * puis des couleurs fixes par-dessus. Vérifiée à l'octet contre les vecteurs calculés par le pack.
 */
public final class ClothTint {

    //                                          pivot gamma satO  hO   aO   gain  ajout desat hL  aL
    private static final Map<String, double[]> MATERIALS = Map.ofEntries(
            Map.entry("peau", new double[]{.66, 1.05, .42, 6, .55, .20, .035, .30, 38, .30}),
            Map.entry("cheveux", new double[]{.50, 1.10, .20, 8, .22, .85, .050, .30, 40, .15}),
            Map.entry("iris", new double[]{.55, 1.00, .25, 235, .10, .70, .080, .25, 60, .10}),
            Map.entry("levres", new double[]{.66, 1.05, .30, 350, .35, .30, .060, .30, 15, .30}),
            Map.entry("tissu", new double[]{.66, 1.00, .15, 235, .10, .25, .030, .15, 50, .08}),
            Map.entry("coton", new double[]{.62, 1.06, .16, 235, .10, .50, .055, .22, 50, .08}),
            Map.entry("laine", new double[]{.64, 1.15, .18, 240, .08, .30, .045, .20, 45, .08}),
            Map.entry("denim", new double[]{.58, 1.10, .16, 228, .20, .62, .230, .66, 212, .25}),
            Map.entry("cuir", new double[]{.46, 1.18, .12, 10, .10, .85, .110, .30, 38, .12}),
            Map.entry("satin", new double[]{.52, 1.12, .22, 330, .06, .75, .090, .32, 45, .10}),
            Map.entry("metal", new double[]{.50, 1.25, .10, 230, .10, .95, .260, .55, 48, .15}),
            Map.entry("plastique", new double[]{.55, 1.05, .10, 235, .06, .55, .120, .35, 50, .05}));

    private ClothTint() {
    }

    /** Les 256 couleurs {@code RRGGBB} d'une couleur {@code #RRGGBB} dans une matière. */
    public static int[] ramp(String material, String color) {
        double[] m = MATERIALS.get(material);
        if (m == null) {
            throw new IllegalArgumentException("matière inconnue : " + material);
        }
        return TintRamp.ramp(TintRamp.rgb(color), m);
    }

    /**
     * La texture teinte d'une pièce, en ARGB ; l'alpha est celui de l'image de gris.
     *
     * @param gray  le gris dans chaque canal, l'alpha découpe
     * @param zones le poids de chaque zone en rouge, vert, bleu ; {@code null} : tout en zone 1
     * @param fixed des couleurs non teintées à poser par-dessus avec leur alpha, ou {@code null}
     * @param ramps une table par zone
     */
    public static int[] compose(int[] gray, @Nullable int[] zones, @Nullable int[] fixed, int[][] ramps) {
        int[] out = new int[gray.length];
        for (int i = 0; i < gray.length; i++) {
            int alpha = gray[i] >>> 24;
            if (alpha == 0) {
                continue;
            }
            int value = gray[i] >> 16 & 0xFF;
            float r = 0, g = 0, b = 0;
            if (zones == null) {
                int rgb = ramps[0][value];
                r = rgb >> 16 & 0xFF;
                g = rgb >> 8 & 0xFF;
                b = rgb & 0xFF;
            } else {
                float total = 0;
                for (int zone = 0; zone < ramps.length; zone++) {
                    int weight = zones[i] >> 16 - zone * 8 & 0xFF;
                    if (weight != 0) {
                        int rgb = ramps[zone][value];
                        r += (rgb >> 16 & 0xFF) * (float) weight;
                        g += (rgb >> 8 & 0xFF) * (float) weight;
                        b += (rgb & 0xFF) * (float) weight;
                        total += weight;
                    }
                }
                float divisor = Math.max(total, 1);
                r /= divisor;
                g /= divisor;
                b /= divisor;
            }
            if (fixed != null) {
                float share = (fixed[i] >>> 24) / 255f;
                r = r * (1 - share) + (fixed[i] >> 16 & 0xFF) * share;
                g = g * (1 - share) + (fixed[i] >> 8 & 0xFF) * share;
                b = b * (1 - share) + (fixed[i] & 0xFF) * share;
            }
            out[i] = alpha << 24 | channel(r) << 16 | channel(g) << 8 | channel(b);
        }
        return out;
    }

    private static int channel(float value) {
        return (int) Math.max(0, Math.min(255, value + .5f));
    }
}
