package fr.eriniumgroup.roleplay.character;

import fr.eriniumgroup.roleplay.character.appearance.Appearance;
import fr.eriniumgroup.roleplay.character.appearance.Catalog;
import fr.eriniumgroup.roleplay.character.appearance.Cuboids;
import fr.eriniumgroup.roleplay.character.appearance.HairModel;
import fr.eriniumgroup.roleplay.character.appearance.SkinComposer;
import fr.eriniumgroup.roleplay.character.appearance.TintRamp;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Le catalogue livré avec le mod, la validation des demandes, la teinte et la composition. */
class AppearanceTest {

    private final Catalog catalog = Catalog.get();

    private static Appearance with(Appearance a, String skin, String hair, int gray, String streaks, List<String> details) {
        return new Appearance(a.sex(), a.body(), skin, a.eyes(), a.iris(), a.nose(), a.mouth(), a.brows(), hair,
                a.hairColor(), gray, streaks, a.beard(), a.mustache(), details, a.underwear(), a.underwearColor());
    }

    @Test
    void defaultsAndRandomAppearancesAreAllowed() {
        Random random = new Random(7);
        for (String sex : Catalog.SEXES) {
            assertEquals("", catalog.problem(catalog.initial(sex)).orElse(""));
            for (int i = 0; i < 200; i++) {
                Appearance a = catalog.random(sex, random);
                assertEquals("", catalog.problem(a).orElse(""), a.toString());
            }
        }
    }

    @Test
    void jsonRoundTripKeepsEveryValue() {
        Appearance a = catalog.random("f", new Random(3));
        assertEquals(a, Appearance.parse(a.toJson().toString()).orElseThrow());
    }

    @Test
    void forgedValuesAreRefused() {
        Appearance a = catalog.initial("m");
        assertEquals("skin", catalog.problem(with(a, "#00FF00", a.hair(), 0, "", List.of())).orElseThrow());
        assertEquals("hair", catalog.problem(with(a, a.skin(), "male/courts/inconnue", 0, "", List.of())).orElseThrow());
        assertEquals("gray", catalog.problem(with(a, a.skin(), a.hair(), 101, "", List.of())).orElseThrow());
        assertEquals("streaks", catalog.problem(with(a, a.skin(), a.hair(), 0, "rouge", List.of())).orElseThrow());
        assertEquals("details", catalog.problem(with(a, a.skin(), a.hair(), 0, "", List.of("x"))).orElseThrow());
        assertTrue(Appearance.parse("x".repeat(Appearance.MAX_JSON + 1)).isEmpty());
        assertTrue(Appearance.parse("{\"sex\":\"m\"}").isEmpty());
    }

    /** Une pièce retirée du pack ne casse pas un personnage déjà créé : elle est remplacée, le reste est gardé. */
    @Test
    void aPieceGoneFromThePackFallsBack() {
        Appearance a = catalog.initial("m");
        Appearance old = with(a, a.skin(), "male/courts/disparue", 30, "", List.of("disparu"));
        Appearance fixed = catalog.normalize(old);
        assertEquals("", fixed.hair());
        assertEquals(30, fixed.gray());
        assertEquals(List.of(), fixed.details());
    }

    @Test
    void everyLayerAndHairFileOfTheCatalogIsShipped() throws IOException {
        List<String> files = new ArrayList<>();
        for (String category : catalog.order()) {
            catalog.options(category).forEach(o -> o.layers().values()
                    .forEach(layers -> layers.forEach(l -> files.add(l.file() + ".png"))));
        }
        catalog.allHair().forEach(h -> {
            files.add("hair/" + h.id() + "/base.png");
            files.add("hair/" + h.id() + "/zones.png");
            files.add("hair/" + h.id() + "/geometry.json");
        });
        for (String file : files) {
            try (InputStream in = Catalog.class.getResourceAsStream(Catalog.ROOT + file)) {
                assertNotNull(in, file);
                if (file.endsWith(".png")) {
                    int size = file.startsWith("hair/") ? SkinComposer.HAIR_SIZE : SkinComposer.SIZE;
                    assertEquals(size, ImageIO.read(in).getWidth(), file);
                }
            }
        }
        for (String sex : Catalog.SEXES) {
            for (String category : catalog.order()) {
                if (!"details".equals(category)) {
                    assertTrue(!catalog.ids(category, sex).isEmpty(), category + " vide pour " + sex);
                }
            }
        }
    }

    /** Le jeu ne retire un texel que sous un alpha de 0,1 : divisé par cinq, il n'en reste que ce qui est couvert à moitié. */
    @Test
    void hairAlphaIsCutAtHalfCoverage() {
        int[] image = {0xFFFF0000, 0x82FF0000, 0x7FFF0000, 0x00FF0000};
        SkinComposer.cutAtHalf(image);
        assertArrayEquals(new int[]{0x33FF0000, 0x1AFF0000, 0x19FF0000, 0x00FF0000}, image);
    }

    /** Les coordonnées des faces sont écrites en pixels de l'atlas : mal divisées, elles sortent de l'image. */
    @Test
    void hairFacesReadInsideTheirAtlas() {
        float widest = 0;
        for (var hair : catalog.allHair()) {
            for (Cuboids.Quad quad : HairModel.get(hair.id())) {
                for (int corner = 0; corner < 4; corner++) {
                    float u = quad.corners()[corner * 5 + 3], v = quad.corners()[corner * 5 + 4];
                    assertTrue(u >= 0 && u <= 1 && v >= 0 && v <= 1, hair.id() + " : " + u + " ; " + v);
                    widest = Math.max(widest, u);
                }
            }
        }
        assertTrue(widest > 0.9f, "les atlas sont lus sur toute leur largeur : " + widest);
    }

    /** Valeurs calculées par {@code teinte.py} du pack : le Java donne les mêmes. */
    @Test
    void tintRampMatchesThePackFormula() {
        assertRamp(TintRamp.hair("#65402A"), "000000", "2F1B11", "65402A", "84593E", "9D6F51", "C89876");
        Appearance a = catalog.initial("m");
        Appearance skin = with(a, "#F0AE84", a.hair(), 0, "", List.of());
        assertRamp(TintRamp.table("skin", skin), "000000", "573426", "B47A5B", "F0AE84", "FFC399", "FFD4AF");
        Appearance tanned = with(a, "#C27F52", a.hair(), 0, "", List.of());
        assertArrayEquals(TintRamp.table("warm", tanned), TintRamp.table("skin", with(a, "#B4432F", a.hair(), 0, "", List.of())));
        assertArrayEquals(TintRamp.table("cold", tanned), TintRamp.table("skin", with(a, "#905B4D", a.hair(), 0, "", List.of())));
    }

    private static void assertRamp(int[] table, String... expected) {
        int[] at = {0, 64, 128, 168, 200, 255};
        for (int i = 0; i < at.length; i++) {
            assertEquals(Integer.parseInt(expected[i], 16), table[at[i]], "entrée " + at[i]);
        }
    }

    @Test
    void hairGraysTileByTileAndKeepsItsCutout() {
        Appearance a = catalog.initial("m");
        int[] base = {0xFF808080, 0xFF808080, 0x00000000, 0xFF808080};
        // Seuils de grisonnement 80, 200, 80, aucun ; le dernier texel est une mèche.
        int[] zones = {0xFF005000, 0xFF00C800, 0xFF005000, 0xFF0000FF};
        int[] young = SkinComposer.hair(base, zones, a);
        assertEquals(young[0], young[1]);
        assertEquals(0, young[2]);
        Appearance graying = with(a, a.skin(), a.hair(), 40, "#CF5686", List.of());
        int[] out = SkinComposer.hair(base, zones, graying);
        assertTrue(out[0] != young[0], "seuil 80 grisonné à 40 %");
        assertEquals(young[1], out[1], "seuil 200 encore de couleur");
        assertTrue(out[3] != young[3] && out[3] != out[0], "mèche colorée");
    }

    /** Des mèches d'un blanc pur sur une couleur vive font des rayures : un cheveu gris reste proche de la sienne. */
    @Test
    void aGrayHairKeepsAHintOfItsColour() {
        Appearance a = catalog.initial("m");
        int[] base = {0xFF808080};
        int[] zones = {0xFF005000};
        int young = SkinComposer.hair(base, zones, a)[0];
        int gray = SkinComposer.hair(base, zones, with(a, a.skin(), a.hair(), 100, "", List.of()))[0];
        assertTrue((gray >> 16 & 0xFF) > (gray & 0xFF), "teinte chaude perdue : " + Integer.toHexString(gray));
        assertTrue(saturation(gray) < saturation(young) / 2, "pas assez gris : " + Integer.toHexString(gray));
    }

    /** Un calque haute définition est surtout vide : on n'en garde que le rectangle peint, au même endroit. */
    @Test
    void aCroppedLayerComposesWhereItWasPainted() {
        int[] full = new int[8 * 8];
        full[2 * 8 + 3] = 0xFF112233;
        full[4 * 8 + 5] = 0x80445566;
        SkinComposer.Pixels layer = SkinComposer.Pixels.crop(full, 8);
        assertEquals(List.of(3, 2, 3, 3), List.of(layer.x(), layer.y(), layer.width(), layer.height()));
        int[] out = new int[8 * 8];
        SkinComposer.over(out, 8, layer, null);
        assertArrayEquals(full, out);
    }

    /** La version légère d'un skin moyenne les texels peints, sans que le vide l'assombrisse. */
    @Test
    void shrinkingAveragesPaintedTexelsOnly() {
        int[] full = {0xFF204060, 0xFF608020, 0x00000000, 0x00000000};
        assertArrayEquals(new int[]{0x80406040}, SkinComposer.shrink(full, 2, 2));
    }

    /** Le lissage et les mipmaps lisent les voisins d'un texel de bord : ils doivent y trouver sa couleur, pas du noir. */
    @Test
    void colourSpreadsAroundThePaintWithoutBecomingVisible() {
        int[] image = new int[5 * 5];
        image[2 * 5 + 2] = 0xFFAA5533;
        SkinComposer.bleed(image, 5, 1);
        assertEquals(0x00AA5533, image[2 * 5 + 1]);
        assertEquals(0x00AA5533, image[1 * 5 + 2]);
        assertEquals(0, image[2 * 5]);
        assertEquals(0xFFAA5533, image[2 * 5 + 2]);
    }

    private static double saturation(int argb) {
        int r = argb >> 16 & 0xFF, g = argb >> 8 & 0xFF, b = argb & 0xFF;
        int max = Math.max(r, Math.max(g, b));
        return max == 0 ? 0 : (max - Math.min(r, Math.min(g, b))) / (double) max;
    }
}
