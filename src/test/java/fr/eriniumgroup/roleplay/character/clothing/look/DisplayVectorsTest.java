package fr.eriniumgroup.roleplay.character.clothing.look;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import fr.eriniumgroup.roleplay.character.appearance.Cuboids;
import fr.eriniumgroup.roleplay.character.appearance.HairModel;
import fr.eriniumgroup.roleplay.character.clothing.ClothingCatalog;
import fr.eriniumgroup.roleplay.character.clothing.Worn;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * La géométrie des vêtements reproduit celle du moteur du pack ({@code affichage.json}, calculé par ses outils avec
 * {@code tools/Generer-VecteursAffichage.py}) : faces des volumes, coupe des cheveux, pièces ajustées, loi des jupes,
 * pièces dessinées.
 */
class DisplayVectorsTest {

    private static final JsonObject VECTORS = Vectors.read("/clothing/affichage.json");

    private static List<JsonObject> cases(String name) {
        List<JsonObject> list = new ArrayList<>();
        VECTORS.getAsJsonArray(name).forEach(element -> list.add(element.getAsJsonObject()));
        return list;
    }

    private static List<ClothingCatalog.Piece> pieces(JsonArray ids) {
        List<ClothingCatalog.Piece> list = new ArrayList<>();
        ids.forEach(id -> list.add(ClothingCatalog.get().piece(id.getAsString()).orElseThrow()));
        return list;
    }

    @Test
    void cuboidFacesAreThoseOfThePack() {
        for (JsonObject test : cases("quads")) {
            String piece = test.get("piece").getAsString();
            Geometry geometry = Geometry.load(piece);
            Map<Bone, List<Cuboids.Quad>> quads = geometry.quads();
            Map<Bone, Integer> next = new java.util.EnumMap<>(Bone.class);
            int total = 0;
            for (JsonElement element : test.getAsJsonArray("faces")) {
                JsonObject face = element.getAsJsonObject();
                Bone bone = Bone.byId(face.get("bone").getAsString());
                int index = next.merge(bone, 1, Integer::sum) - 1;
                Cuboids.Quad quad = quads.get(bone).get(index);
                JsonArray normal = face.getAsJsonArray("normal");
                assertArrayEquals(new float[]{normal.get(0).getAsFloat(), -normal.get(1).getAsFloat(),
                        normal.get(2).getAsFloat()}, new float[]{quad.nx(), quad.ny(), quad.nz()}, 2e-4f, piece);
                for (int corner = 0; corner < 4; corner++) {
                    JsonArray c = face.getAsJsonArray("corners").get(corner).getAsJsonArray();
                    float[] expected = {(float) ((c.get(0).getAsDouble() - bone.pivotX()) / 16),
                            (float) ((bone.pivotY() - c.get(1).getAsDouble()) / 16),
                            (float) ((c.get(2).getAsDouble() - bone.pivotZ()) / 16),
                            (float) (c.get(3).getAsDouble() / geometry.atlas()),
                            (float) (c.get(4).getAsDouble() / geometry.atlas())};
                    float[] actual = java.util.Arrays.copyOfRange(quad.corners(), corner * 5, corner * 5 + 5);
                    assertArrayEquals(expected, actual, 2e-4f, piece + " face " + total);
                }
                total++;
            }
            assertEquals(total, quads.values().stream().mapToInt(List::size).sum(), piece);
        }
    }

    @Test
    void hairIsCutUnderAHatAsInThePack() {
        for (JsonObject test : cases("hair")) {
            String hair = test.get("hair").getAsString();
            JsonArray cut = test.getAsJsonArray("cut");
            List<Cuboids.Quad> quads = HairModel.get(hair, cut.get(0).getAsDouble(), cut.get(1).getAsDouble());
            JsonArray triangles = test.getAsJsonArray("triangles");
            assertEquals(triangles.size(), quads.size(), hair);
            for (int i = 0; i < quads.size(); i++) {
                float[] corners = quads.get(i).corners();
                JsonArray t = triangles.get(i).getAsJsonArray();
                for (int point = 0; point < 3; point++) {
                    float[] expected = {t.get(point * 5).getAsFloat() / 16,
                            (24 - t.get(point * 5 + 1).getAsFloat()) / 16, t.get(point * 5 + 2).getAsFloat() / 16,
                            t.get(point * 5 + 3).getAsFloat() / 2048, t.get(point * 5 + 4).getAsFloat() / 2048};
                    assertArrayEquals(expected, java.util.Arrays.copyOfRange(corners, point * 5, point * 5 + 5), 2e-4f,
                            hair + " triangle " + i);
                }
                // Le quatrième sommet répète le troisième : un triangle dans un tampon de quadrilatères.
                assertArrayEquals(java.util.Arrays.copyOfRange(corners, 10, 15),
                        java.util.Arrays.copyOfRange(corners, 15, 20));
            }
        }
    }

    @Test
    void fittedPiecesAreTightenedAsInThePack() {
        for (JsonObject test : cases("tight")) {
            List<String> ids = new ArrayList<>();
            test.getAsJsonArray("pieces").forEach(id -> ids.add(id.getAsString()));
            List<String> withVolume = ids.stream().filter(id -> !Geometry.load(id).cuboids().isEmpty()).toList();
            List<Geometry> tightened = Tighten.apply(withVolume.stream().map(Geometry::load).toList());
            for (JsonElement element : test.getAsJsonArray("adjusted")) {
                JsonObject adjusted = element.getAsJsonObject();
                String id = adjusted.get("piece").getAsString();
                Geometry geometry = tightened.get(withVolume.indexOf(id));
                for (JsonElement cuboidElement : adjusted.getAsJsonArray("cuboids")) {
                    JsonObject expected = cuboidElement.getAsJsonObject();
                    int index = expected.get("index").getAsInt();
                    Geometry.Cuboid cuboid = geometry.cuboids().get(index);
                    assertVector(expected.getAsJsonArray("from"), cuboid.from(), ids + " " + id + " from " + index);
                    assertVector(expected.getAsJsonArray("to"), cuboid.to(), ids + " " + id + " to " + index);
                    assertVector(expected.getAsJsonArray("pivot"), cuboid.pivot(), ids + " " + id + " pivot " + index);
                }
            }
        }
    }

    private static void assertVector(JsonArray expected, double[] actual, String what) {
        assertArrayEquals(new double[]{expected.get(0).getAsDouble(), expected.get(1).getAsDouble(),
                expected.get(2).getAsDouble()}, actual, 2e-4, what);
    }

    @Test
    void skirtsAndShortenedStepFollowTheLawOfThePack() {
        for (JsonObject test : cases("skirts")) {
            JsonArray ids = test.getAsJsonArray("pieces");
            var law = SkirtLaw.of(pieces(ids));
            if (test.get("law").isJsonNull()) {
                assertNull(law.orElse(null), ids.toString());
                continue;
            }
            assertEquals(test.getAsJsonArray("law").get(0).getAsDouble(), law.orElseThrow().flare(), 1e-3);
            assertEquals(test.getAsJsonArray("law").get(1).getAsDouble(), law.orElseThrow().bottom(), 1e-3);
            for (JsonElement element : test.getAsJsonArray("poses")) {
                JsonObject pose = element.getAsJsonObject();
                double leg = pose.get("leg").getAsDouble();
                double right = leg * law.get().stride(), left = -leg * law.get().stride();
                assertEquals(pose.get("right").getAsDouble(), right, 1e-3, ids + " " + leg);
                assertEquals(pose.get("left").getAsDouble(), left, 1e-3, ids + " " + leg);
                double front = law.get().panel(right, left);
                assertEquals(pose.get("front").getAsDouble(), front, 1e-3, ids + " " + leg);
                assertEquals(pose.get("back").getAsDouble(), -front, 1e-3, ids + " " + leg);
            }
        }
    }

    @Test
    void whatIsDrawnUnderneathAndOverTheHeadIsAsInThePack() {
        for (JsonObject test : cases("drawn")) {
            List<Worn> worn = new ArrayList<>();
            test.getAsJsonArray("pieces").forEach(id -> worn.add(new Worn(id.getAsString(), 0)));
            Look look = Look.of(worn);
            String what = test.get("pieces").toString();
            List<String> drawn = new ArrayList<>();
            test.getAsJsonArray("drawn").forEach(id -> drawn.add(id.getAsString()));
            assertEquals(drawn, look.layers().stream().map(layer -> layer.piece().id()).toList(), what);
            assertEquals(test.get("hideHair").getAsBoolean(), look.hideHair(), what);
            assertEquals(test.get("hidesUnderwear").getAsBoolean(), look.hidesUnderwear(), what);
            assertEquals(test.get("bareWaist").getAsBoolean(), look.bareWaist(), what);
            if (test.get("cut").isJsonNull()) {
                assertNull(look.hairCut(), what);
            } else {
                JsonArray cut = test.getAsJsonArray("cut");
                assertArrayEquals(new double[]{cut.get(0).getAsDouble(), cut.get(1).getAsDouble()}, look.hairCut());
            }
        }
    }
}
