package fr.eriniumgroup.roleplay.character.appearance;

/**
 * La teinte « rampe-v2 » du pack (formule et essais : {@code sourceapparence/essai-v2/NOTES.md}) : les textures sont des
 * gris neutres, et teinter un pixel revient à lire une table de 256 couleurs. Le gris pivot redonne la couleur choisie ;
 * au-dessous l'ombre se sature, au-dessus le reflet s'éclaircit et dérive de teinte.
 */
public final class TintRamp {

    //                                  pivot gamma satO  hO   aO   gain  ajout desat hL  aL
    static final double[] SKIN = {.66, 1.05, .42, 6, .55, .20, .035, .30, 38, .30};
    static final double[] HAIR = {.50, 1.10, .20, 8, .22, .85, .050, .30, 40, .15};
    static final double[] IRIS = {.55, 1.00, .25, 235, .10, .70, .080, .25, 60, .10};
    static final double[] LIPS = {.66, 1.05, .30, 350, .35, .30, .060, .30, 15, .30};
    static final double[] CLOTH = {.66, 1.00, .15, 235, .10, .25, .030, .15, 50, .08};

    private TintRamp() {
    }

    /** {@code skin}, {@code warm}, {@code cold}, {@code lips}, {@code hair}, {@code iris} ou {@code cloth}. */
    public static int[] table(String tint, Appearance a) {
        return switch (tint) {
            case "skin" -> ramp(rgb(a.skin()), SKIN);
            case "warm" -> ramp(warm(rgb(a.skin())), SKIN);
            case "cold" -> ramp(cold(rgb(a.skin())), SKIN);
            case "lips" -> ramp(lips(rgb(a.skin())), LIPS);
            case "hair" -> ramp(rgb(a.hairColor()), HAIR);
            case "iris" -> ramp(rgb(a.iris()), IRIS);
            case "cloth" -> ramp(rgb(a.underwearColor()), CLOTH);
            default -> throw new IllegalArgumentException("teinte inconnue : " + tint);
        };
    }

    public static int[] hair(String color) {
        return ramp(rgb(color), HAIR);
    }

    public static int rgb(String hex) {
        return Integer.parseInt(hex.substring(1), 16);
    }

    /** La formule : {@code m} est pivot, gamma, satO, hO, aO, gain, ajout, desat, hL, aL d'une matière. */
    public static int[] ramp(int rgb, double[] m) {
        double[] c = toHsv(rgb);
        double h = c[0], s = c[1], v = c[2], p = m[0];
        int[] table = new int[256];
        for (int i = 0; i < 256; i++) {
            double t = i / 255.0;
            if (t <= p) {
                double u = 1 - t / p;
                table[i] = toRgb(toward(h, m[3], m[4] * u), Math.min(1, s * (1 + m[2] * u)), v * Math.pow(t / p, m[1]));
            } else {
                double u = (t - p) / (1 - p);
                table[i] = toRgb(toward(h, m[8], m[9] * u), s * (1 - m[7] * u),
                        Math.min(1, v * (1 + m[5] * u) + m[6] * u));
            }
        }
        return table;
    }

    /** Sang sous la peau : joues, nez, articulations. */
    static int warm(int skin) {
        double[] c = toHsv(skin);
        return toRgb(toward(c[0], 4, .75), Math.min(1, c[1] * 1.28), c[2] * .93);
    }

    /** Orbites, creux. */
    static int cold(int skin) {
        double[] c = toHsv(skin);
        return toRgb(toward(c[0], 330, .22), c[1] * .80, c[2] * .74);
    }

    static int lips(int skin) {
        double[] c = toHsv(skin);
        return toRgb(toward(c[0], 356, .72), Math.min(1, c[1] * 1.12), c[2] * .80);
    }

    /** Glisse la teinte (degrés) vers la cible par le plus court chemin. */
    private static double toward(double h, double target, double part) {
        double d = ((target - h + 540) % 360 + 360) % 360 - 180;
        return h + d * part;
    }

    private static double[] toHsv(int rgb) {
        double r = (rgb >> 16 & 255) / 255.0, g = (rgb >> 8 & 255) / 255.0, b = (rgb & 255) / 255.0;
        double max = Math.max(r, Math.max(g, b)), d = max - Math.min(r, Math.min(g, b)), h = 0;
        if (d > 0) {
            h = max == r ? (g - b) / d : max == g ? 2 + (b - r) / d : 4 + (r - g) / d;
        }
        return new double[]{((h * 60) % 360 + 360) % 360, max == 0 ? 0 : d / max, max};
    }

    private static int toRgb(double h, double s, double v) {
        double x = ((h % 360) + 360) % 360 / 60;
        int i = (int) x % 6;
        double f = x - (int) x, p = v * (1 - s), q = v * (1 - s * f), t = v * (1 - s * (1 - f));
        double r = i == 0 || i == 5 ? v : i == 1 ? q : i == 4 ? t : p;
        double g = i == 1 || i == 2 ? v : i == 0 ? t : i == 3 ? q : p;
        double b = i == 3 || i == 4 ? v : i == 2 ? t : i == 5 ? q : p;
        return (int) (r * 255 + .5) << 16 | (int) (g * 255 + .5) << 8 | (int) (b * 255 + .5);
    }
}
