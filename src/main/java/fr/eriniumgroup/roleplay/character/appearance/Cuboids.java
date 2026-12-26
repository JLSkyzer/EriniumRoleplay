package fr.eriniumgroup.roleplay.character.appearance;

import java.util.List;

/**
 * Les faces des cuboïdes du pack, dans le repère d'un os du modèle joueur : en blocs, x vers la gauche du joueur, y vers
 * le bas, z vers l'arrière, relatives au pivot de l'os. Les géométries du pack sont en pixels du modèle, y vers le haut ;
 * les coins suivent la convention du moteur de rendu du pack ({@code outils/rendu.py}).
 */
public final class Cuboids {

    /** Les six faces, dans l'ordre du moteur de rendu du pack. */
    public static final List<String> FACES = List.of("north", "east", "south", "west", "up", "down");

    /**
     * Une face : quatre coins (haut-gauche, haut-droit, bas-droit, bas-gauche de l'image), leurs coordonnées de texture
     * de 0 à 1, et la normale. {@code corners} : 4 × (x, y, z, u, v).
     */
    public record Quad(float[] corners, float nx, float ny, float nz) {
    }

    private Cuboids() {
    }

    /**
     * @param face     un nom de {@link #FACES}
     * @param rotation degrés autour du pivot du cuboïde, appliqués dans l'ordre Rz · Ry · Rx (Blockbench,
     *                 {@code ModelPart})
     * @param uv       {@code u0, v0, u1, v1} en texels d'un atlas de {@code texture} de côté ; u0 &gt; u1 : retournée
     * @param boneX    pivot de l'os, en pixels du pack (de même {@code boneY}, {@code boneZ})
     */
    public static Quad quad(String face, double[] from, double[] to, double[] rotation, double[] pivot, double[] uv,
                            double texture, double boneX, double boneY, double boneZ) {
        double x0 = from[0], y0 = from[1], z0 = from[2], x1 = to[0], y1 = to[1], z1 = to[2];
        // Haut-gauche, haut-droit, bas-gauche de l'image, vus de l'extérieur, puis la normale.
        double[][] c = switch (face) {
            case "north" -> new double[][]{{x0, y1, z0}, {x1, y1, z0}, {x0, y0, z0}, {0, 0, -1}};
            case "south" -> new double[][]{{x1, y1, z1}, {x0, y1, z1}, {x1, y0, z1}, {0, 0, 1}};
            case "east" -> new double[][]{{x1, y1, z0}, {x1, y1, z1}, {x1, y0, z0}, {1, 0, 0}};
            case "west" -> new double[][]{{x0, y1, z1}, {x0, y1, z0}, {x0, y0, z1}, {-1, 0, 0}};
            case "up" -> new double[][]{{x0, y1, z1}, {x1, y1, z1}, {x0, y1, z0}, {0, 1, 0}};
            case "down" -> new double[][]{{x0, y0, z1}, {x1, y0, z1}, {x0, y0, z0}, {0, -1, 0}};
            default -> throw new IllegalArgumentException("face inconnue : " + face);
        };
        double[][] matrix = euler(rotation[0], rotation[1], rotation[2]);
        double[] topLeft = c[0], topRight = c[1], bottomLeft = c[2];
        double[] bottomRight = {topRight[0] + bottomLeft[0] - topLeft[0], topRight[1] + bottomLeft[1] - topLeft[1],
                topRight[2] + bottomLeft[2] - topLeft[2]};
        float u0 = (float) (uv[0] / texture), v0 = (float) (uv[1] / texture);
        float u1 = (float) (uv[2] / texture), v1 = (float) (uv[3] / texture);
        float[] corners = new float[20];
        double[][] points = {topLeft, topRight, bottomRight, bottomLeft};
        float[][] coords = {{u0, v0}, {u1, v0}, {u1, v1}, {u0, v1}};
        for (int i = 0; i < 4; i++) {
            double[] p = rotate(matrix, points[i], pivot);
            corners[i * 5] = (float) ((p[0] - boneX) / 16);
            corners[i * 5 + 1] = (float) ((boneY - p[1]) / 16);
            corners[i * 5 + 2] = (float) ((p[2] - boneZ) / 16);
            corners[i * 5 + 3] = coords[i][0];
            corners[i * 5 + 4] = coords[i][1];
        }
        double[] n = rotate(matrix, c[3], new double[3]);
        return new Quad(corners, (float) n[0], (float) -n[1], (float) n[2]);
    }

    private static double[] rotate(double[][] m, double[] point, double[] pivot) {
        double[] out = new double[3];
        for (int row = 0; row < 3; row++) {
            out[row] = pivot[row];
            for (int column = 0; column < 3; column++) {
                out[row] += m[row][column] * (point[column] - pivot[column]);
            }
        }
        return out;
    }

    /** Rz · Ry · Rx, angles en degrés. */
    private static double[][] euler(double rx, double ry, double rz) {
        double a = Math.toRadians(rx), b = Math.toRadians(ry), c = Math.toRadians(rz);
        double sa = Math.sin(a), ca = Math.cos(a), sb = Math.sin(b), cb = Math.cos(b), sc = Math.sin(c), cc = Math.cos(c);
        return new double[][]{
                {cc * cb, cc * sb * sa - sc * ca, cc * sb * ca + sc * sa},
                {sc * cb, sc * sb * sa + cc * ca, sc * sb * ca - cc * sa},
                {-sb, cb * sa, cb * ca}};
    }
}
