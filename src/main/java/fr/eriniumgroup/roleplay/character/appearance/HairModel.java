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
 * Les faces d'une coiffure ({@code rp.cuboids.v1}), prêtes à dessiner dans le repère de la tête du modèle joueur (voir
 * {@link Cuboids}), entières ou coupées sous un chapeau.
 */
public final class HairModel {

    /** Hauteur du pivot de la tête dans le pack, en pixels du modèle. */
    private static final double HEAD_PIVOT = 24;
    /** Sur combien de pixels, sous la coupe, les cheveux sont ramenés contre le crâne. */
    private static final double PRESSED = 2.5;
    private static final Map<String, List<Cuboids.Quad>> LOADED = new ConcurrentHashMap<>();

    private record Cut(String id, double y, double k) {
    }

    private static final Map<Cut, List<Cuboids.Quad>> CUT = new ConcurrentHashMap<>();

    private HairModel() {
    }

    public static List<Cuboids.Quad> get(String id) {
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

    /**
     * La coiffure sous un chapeau : rien au-dessus de la hauteur {@code y}, et sur 2,5 pixels au-dessous les cheveux
     * ramenés contre le crâne, à {@code k} pixels de lui au plus près du chapeau. Calculé une fois par coiffure et coupe
     * ({@code quads_cheveux} du pack).
     */
    public static List<Cuboids.Quad> get(String id, double y, double k) {
        return CUT.computeIfAbsent(new Cut(id, y, k), cut -> cut(get(cut.id()), cut.y(), cut.k()));
    }

    static List<Cuboids.Quad> read(JsonObject geometry) {
        List<Cuboids.Quad> quads = new ArrayList<>();
        for (JsonElement element : geometry.getAsJsonArray("cuboids")) {
            JsonObject cuboid = element.getAsJsonObject();
            double[] from = vector(cuboid.getAsJsonArray("from"));
            double[] to = vector(cuboid.getAsJsonArray("to"));
            double[] pivot = vector(cuboid.getAsJsonArray("pivot"));
            double[] rotation = vector(cuboid.getAsJsonArray("rotation"));
            for (Map.Entry<String, JsonElement> face : cuboid.getAsJsonObject("uv").entrySet()) {
                quads.add(Cuboids.quad(face.getKey(), from, to, rotation, pivot,
                        vector(face.getValue().getAsJsonArray()), SkinComposer.HAIR_SIZE, 0, HEAD_PIVOT, 0));
            }
        }
        return List.copyOf(quads);
    }

    private static List<Cuboids.Quad> cut(List<Cuboids.Quad> quads, double limit, double skull) {
        List<Cuboids.Quad> out = new ArrayList<>();
        for (Cuboids.Quad quad : quads) {
            float[] c = quad.corners();
            // En pixels du pack, y vers le haut : x, y, z, u, v.
            List<double[]> corners = new ArrayList<>(4);
            for (int i = 0; i < 4; i++) {
                corners.add(new double[]{c[i * 5] * 16.0, HEAD_PIVOT - c[i * 5 + 1] * 16.0, c[i * 5 + 2] * 16.0,
                        c[i * 5 + 3], c[i * 5 + 4]});
            }
            List<double[]> kept = below(corners, limit);
            if (kept.size() < 3) {
                continue;
            }
            for (double[] point : kept) {
                double depth = Math.max(0, Math.min(1, (limit - point[1]) / PRESSED));
                double margin = 4 + skull + (depth < 1 ? 1.6 * depth * depth : 9);
                point[0] = Math.max(-margin, Math.min(margin, point[0]));
                point[2] = Math.max(-margin, Math.min(margin, point[2]));
            }
            // En éventail : chaque triangle est un quadrilatère dont le dernier sommet est répété.
            for (int i = 1; i < kept.size() - 1; i++) {
                double[][] triangle = {kept.get(0), kept.get(i), kept.get(i + 1), kept.get(i + 1)};
                float[] corner = new float[20];
                for (int point = 0; point < 4; point++) {
                    double[] p = triangle[point];
                    corner[point * 5] = (float) (p[0] / 16);
                    corner[point * 5 + 1] = (float) ((HEAD_PIVOT - p[1]) / 16);
                    corner[point * 5 + 2] = (float) (p[2] / 16);
                    corner[point * 5 + 3] = (float) p[3];
                    corner[point * 5 + 4] = (float) p[4];
                }
                out.add(new Cuboids.Quad(corner, quad.nx(), quad.ny(), quad.nz()));
            }
        }
        return List.copyOf(out);
    }

    /** Le polygone privé de ce qui dépasse la hauteur {@code limit}. Les points rendus sont des copies. */
    private static List<double[]> below(List<double[]> polygon, double limit) {
        List<double[]> out = new ArrayList<>(polygon.size() + 2);
        for (int i = 0; i < polygon.size(); i++) {
            double[] a = polygon.get(i), b = polygon.get((i + 1) % polygon.size());
            boolean inA = a[1] <= limit, inB = b[1] <= limit;
            if (inA) {
                out.add(a.clone());
            }
            if (inA != inB) {
                double f = (limit - a[1]) / (b[1] - a[1]);
                double[] p = new double[a.length];
                for (int k = 0; k < p.length; k++) {
                    p[k] = a[k] + f * (b[k] - a[k]);
                }
                out.add(p);
            }
        }
        return out;
    }

    private static double[] vector(JsonArray array) {
        double[] out = new double[array.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = array.get(i).getAsDouble();
        }
        return out;
    }
}
