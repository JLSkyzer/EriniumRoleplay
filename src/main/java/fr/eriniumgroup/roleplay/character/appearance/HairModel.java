package fr.eriniumgroup.roleplay.character.appearance;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Les faces d'une coiffure ({@code rp.cuboids.v1}), prêtes à dessiner dans le repère de la tête du modèle joueur : en
 * blocs, x vers la gauche du joueur, y vers le bas, z vers l'arrière, relatives au pivot de la tête. Même convention de
 * faces que le moteur de rendu du pack ({@code outils/rendu.py}).
 */
public final class HairModel {

    /** Hauteur du pivot de la tête dans le pack, en pixels du modèle. */
    private static final double HEAD_PIVOT = 24;
    private static final double TEXTURE = SkinComposer.HAIR_SIZE;
    private static final Map<String, List<Quad>> LOADED = new ConcurrentHashMap<>();

    /**
     * Une face : quatre coins (haut-gauche, haut-droit, bas-droit, bas-gauche de l'image), leurs coordonnées de texture
     * de 0 à 1, et la normale. {@code corners} : 4 × (x, y, z, u, v).
     */
    public record Quad(float[] corners, float nx, float ny, float nz) {
    }

    private HairModel() {
    }

    public static List<Quad> get(String id) {
        return LOADED.computeIfAbsent(id, key -> {
            String file = Catalog.ROOT + "hair/" + key + "/geometry.json";
            try (InputStream in = HairModel.class.getResourceAsStream(file)) {
                if (in == null) {
                    return List.of();
                }
                try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                    return read(JsonParser.parseReader(reader).getAsJsonObject());
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    static List<Quad> read(JsonObject geometry) {
        List<Quad> quads = new ArrayList<>();
        for (JsonElement element : geometry.getAsJsonArray("cuboids")) {
            JsonObject cuboid = element.getAsJsonObject();
            double[] from = vector(cuboid.getAsJsonArray("from"));
            double[] to = vector(cuboid.getAsJsonArray("to"));
            double[] pivot = vector(cuboid.getAsJsonArray("pivot"));
            double[] rotation = vector(cuboid.getAsJsonArray("rotation"));
            double[][] matrix = euler(rotation[0], rotation[1], rotation[2]);
            for (Map.Entry<String, JsonElement> face : cuboid.getAsJsonObject("uv").entrySet()) {
                JsonArray uv = face.getValue().getAsJsonArray();
                quads.add(quad(face.getKey(), from, to, pivot, matrix, uv));
            }
        }
        return List.copyOf(quads);
    }

    private static Quad quad(String face, double[] f, double[] t, double[] pivot, double[][] matrix, JsonArray uv) {
        double x0 = f[0], y0 = f[1], z0 = f[2], x1 = t[0], y1 = t[1], z1 = t[2];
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
        double[] topLeft = c[0], topRight = c[1], bottomLeft = c[2];
        double[] bottomRight = {topRight[0] + bottomLeft[0] - topLeft[0], topRight[1] + bottomLeft[1] - topLeft[1],
                topRight[2] + bottomLeft[2] - topLeft[2]};
        float u0 = (float) (uv.get(0).getAsDouble() / TEXTURE), v0 = (float) (uv.get(1).getAsDouble() / TEXTURE);
        float u1 = (float) (uv.get(2).getAsDouble() / TEXTURE), v1 = (float) (uv.get(3).getAsDouble() / TEXTURE);
        float[] corners = new float[20];
        double[][] points = {topLeft, topRight, bottomRight, bottomLeft};
        float[][] coords = {{u0, v0}, {u1, v0}, {u1, v1}, {u0, v1}};
        for (int i = 0; i < 4; i++) {
            double[] p = rotate(matrix, points[i], pivot);
            corners[i * 5] = (float) (p[0] / 16);
            corners[i * 5 + 1] = (float) ((HEAD_PIVOT - p[1]) / 16);
            corners[i * 5 + 2] = (float) (p[2] / 16);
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

    /** Rz · Ry · Rx, angles en degrés (l'ordre de Blockbench et de {@code ModelPart}). */
    private static double[][] euler(double rx, double ry, double rz) {
        double a = Math.toRadians(rx), b = Math.toRadians(ry), c = Math.toRadians(rz);
        double sa = Math.sin(a), ca = Math.cos(a), sb = Math.sin(b), cb = Math.cos(b), sc = Math.sin(c), cc = Math.cos(c);
        return new double[][]{
                {cc * cb, cc * sb * sa - sc * ca, cc * sb * ca + sc * sa},
                {sc * cb, sc * sb * sa + cc * ca, sc * sb * ca - cc * sa},
                {-sb, cb * sa, cb * ca}};
    }

    private static double[] vector(JsonArray array) {
        return new double[]{array.get(0).getAsDouble(), array.get(1).getAsDouble(), array.get(2).getAsDouble()};
    }
}
