package fr.eriniumgroup.roleplay.character;

import com.google.gson.JsonParser;
import fr.eriniumgroup.roleplay.character.appearance.Appearance;
import fr.eriniumgroup.roleplay.character.appearance.Catalog;
import fr.eriniumgroup.roleplay.character.appearance.SkinComposer;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Ce que les vêtements changent au skin composé. */
class SkinClothesTest {

    private static final int SIZE = SkinComposer.SIZE;
    private static final int BODY = 0xFF112233, UNDERWEAR = 0xFFAABBCC, PIECE = 0xFF00FF00, HAIR = 0xFF0000FF;

    /** Un corps et des sous-vêtements qui couvrent tout : on voit où ils restent. */
    private static final Catalog CATALOG = Catalog.read(JsonParser.parseString("""
            {"format":1,"order":["body","underwear"],
             "body":[{"id":"b","layers":{"m":[{"file":"body","tint":"fixed"}]}}],
             "underwear":[{"id":"u","layers":{"m":[{"file":"underwear","tint":"fixed"}]}}],
             "hair":[],"palettes":{}}""").getAsJsonObject());

    private static final Appearance APPEARANCE = new Appearance("m", "b", "#ffffff", "", "#ffffff", "", "", "", "",
            "#ffffff", 0, "", "", "", List.of(), "u", "#ffffff");

    private static SkinComposer.Pixels full(int argb) {
        int[] pixels = new int[SIZE * SIZE];
        Arrays.fill(pixels, argb);
        return new SkinComposer.Pixels(0, 0, SIZE, SIZE, pixels);
    }

    private static int[] skin(SkinComposer.Clothes clothes, List<SkinComposer.Pixels> overlays) {
        return SkinComposer.skin(CATALOG, APPEARANCE, file -> full(file.equals("body") ? BODY : UNDERWEAR), clothes,
                overlays);
    }

    /** Le texel du point (u, v) d'un skin ordinaire de 64. */
    private static int at(int[] skin, int u, int v) {
        return skin[v * (SIZE / 64) * SIZE + u * (SIZE / 64)];
    }

    @Test
    void underTrousersTheWaistHasNoUnderwear() {
        int[] out = skin(new SkinComposer.Clothes(false, true, List.of()), List.of());
        assertEquals(BODY, at(out, 16, 28));
        assertEquals(BODY, at(out, 39, 31));
        assertEquals(UNDERWEAR, at(out, 20, 27));
        assertEquals(UNDERWEAR, at(out, 15, 30));
        assertEquals(UNDERWEAR, at(out, 40, 30));
        assertEquals(UNDERWEAR, at(out, 4, 30));
    }

    @Test
    void aPieceWithABareBackRemovesAllUnderwear() {
        int[] out = skin(new SkinComposer.Clothes(true, false, List.of()), List.of());
        assertEquals(BODY, at(out, 20, 22));
        assertEquals(BODY, at(out, 4, 22));
    }

    @Test
    void paintedLayersGoOverUnderwearAndUnderHairShadows() {
        SkinComposer.Pixels piece = new SkinComposer.Pixels(0, 0, 2, 1, new int[]{PIECE, PIECE});
        SkinComposer.Pixels hair = new SkinComposer.Pixels(1, 0, 1, 1, new int[]{HAIR});
        int[] out = skin(new SkinComposer.Clothes(false, false, List.of(piece)), List.of(hair));
        assertEquals(PIECE, out[0]);
        assertEquals(HAIR, out[1]);
        assertEquals(UNDERWEAR, out[2]);
    }

    @Test
    void aPieceShadowIsBlackWithTheEnlargedGrayAsAlpha() {
        int[] shadow = SkinComposer.shadow(new int[]{0, 200, 0, 200}, 2, 4);
        assertEquals(0, shadow[0]);
        // Entre les deux colonnes de l'image d'origine : un quart puis trois quarts.
        assertEquals(50 << 24, shadow[1]);
        assertEquals(150 << 24, shadow[2]);
        assertEquals(200 << 24, shadow[3]);
        assertEquals(50 << 24, shadow[13]);
    }
}
