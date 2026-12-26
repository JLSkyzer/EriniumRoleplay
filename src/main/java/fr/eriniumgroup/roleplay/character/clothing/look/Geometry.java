package fr.eriniumgroup.roleplay.character.clothing.look;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.eriniumgroup.roleplay.character.appearance.Cuboids;
import fr.eriniumgroup.roleplay.character.clothing.ClothingCatalog;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Les volumes d'un vêtement ({@code erinium.vetement.v1}) : des cuboïdes attachés aux os, et le côté de leur atlas. Une
 * pièce seulement peinte sur la peau n'en a aucun.
 */
public record Geometry(int atlas, List<Cuboid> cuboids) {

    /** Un cuboïde « ajusté » : d'où il part (gonflement {@code e}) et vers où il se resserre. */
    public record Fit(double e, String toward) {
    }

    /**
     * @param uv    par face, {@code u0, v0, u1, v1} en texels de l'atlas
     * @param shell une coque autour d'un membre, contre laquelle les pièces ajustées portées dessus se resserrent
     */
    public record Cuboid(Bone bone, double[] from, double[] to, double[] rotation, double[] pivot,
                         Map<String, double[]> uv, boolean shell, @Nullable Fit fit) {
    }

    private static final Map<String, Geometry> LOADED = new ConcurrentHashMap<>();

    public static Geometry read(JsonObject json) {
        List<Cuboid> cuboids = new ArrayList<>();
        for (JsonElement element : json.getAsJsonArray("cuboids")) {
            JsonObject c = element.getAsJsonObject();
            Map<String, double[]> uv = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> face : c.getAsJsonObject("uv").entrySet()) {
                uv.put(face.getKey(), vector(face.getValue().getAsJsonArray()));
            }
            Fit fit = null;
            if (c.has("ajuste")) {
                JsonObject a = c.getAsJsonObject("ajuste");
                fit = new Fit(a.get("e").getAsDouble(), a.get("vers").getAsString());
            }
            cuboids.add(new Cuboid(Bone.byId(c.get("bone").getAsString()), vector(c.getAsJsonArray("from")),
                    vector(c.getAsJsonArray("to")), vector(c.getAsJsonArray("rotation")),
                    vector(c.getAsJsonArray("pivot")), uv, c.has("coque"), fit));
        }
        return new Geometry(json.get("atlas").getAsInt(), List.copyOf(cuboids));
    }

    /** La géométrie d'une pièce du mod, lue une fois. */
    public static Geometry load(String piece) {
        return LOADED.computeIfAbsent(piece, id -> {
            String file = ClothingCatalog.ROOT + "pieces/" + id + "/geometry.json";
            try (InputStream in = Geometry.class.getResourceAsStream(file)) {
                if (in == null) {
                    throw new IllegalStateException("géométrie de vêtement absente : " + id);
                }
                try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                    return read(JsonParser.parseReader(reader).getAsJsonObject());
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    /** Les faces à dessiner, par os, dans le repère de chacun. */
    public Map<Bone, List<Cuboids.Quad>> quads() {
        Map<Bone, List<Cuboids.Quad>> quads = new EnumMap<>(Bone.class);
        for (Cuboid c : cuboids) {
            Bone bone = c.bone();
            for (String face : Cuboids.FACES) {
                double[] uv = c.uv().get(face);
                if (uv != null) {
                    quads.computeIfAbsent(bone, b -> new ArrayList<>()).add(Cuboids.quad(face, c.from(), c.to(),
                            c.rotation(), c.pivot(), uv, atlas, bone.pivotX(), bone.pivotY(), bone.pivotZ()));
                }
            }
        }
        return quads;
    }

    private static double[] vector(JsonArray array) {
        double[] out = new double[array.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = array.get(i).getAsDouble();
        }
        return out;
    }
}
