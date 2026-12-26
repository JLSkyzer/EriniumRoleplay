package fr.eriniumgroup.roleplay.character.clothing.look;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** La teinte des vêtements reproduit à l'octet celle du pack ({@code vecteurs.json}, calculé par ses outils). */
class ClothTintTest {

    private static final JsonObject VECTORS = Vectors.read("/clothing/vecteurs.json");

    @Test
    void rampsAreThoseOfThePack() {
        assertEquals(117, VECTORS.getAsJsonArray("ramps").size());
        for (JsonElement element : VECTORS.getAsJsonArray("ramps")) {
            JsonObject ramp = element.getAsJsonObject();
            String material = ramp.get("material").getAsString(), color = ramp.get("color").getAsString();
            StringBuilder table = new StringBuilder();
            for (int rgb : ClothTint.ramp(material, color)) {
                table.append(String.format("%06X", rgb));
            }
            assertEquals(ramp.get("table").getAsString(), table.toString(), material + " " + color);
        }
    }

    @Test
    void tintedTexelsAreThoseOfThePack() {
        assertEquals(68, VECTORS.getAsJsonArray("tints").size());
        int number = 0;
        for (JsonElement element : VECTORS.getAsJsonArray("tints")) {
            JsonObject tint = element.getAsJsonObject();
            JsonArray colors = tint.getAsJsonArray("colors");
            int[][] ramps = new int[colors.size()][];
            for (int zone = 0; zone < ramps.length; zone++) {
                ramps[zone] = ClothTint.ramp(tint.getAsJsonArray("materials").get(zone).getAsString(),
                        colors.get(zone).getAsString());
            }
            int gray = tint.get("gray").getAsInt();
            int[] zones = tint.get("weights").isJsonNull() ? null : new int[]{argb(255, tint.getAsJsonArray("weights"))};
            int[] fixed = tint.get("fixed").isJsonNull() ? null
                    : new int[]{argb(tint.getAsJsonArray("fixed").get(3).getAsInt(), tint.getAsJsonArray("fixed"))};
            int alpha = 1 + number % 255;
            int[] out = ClothTint.compose(new int[]{alpha << 24 | gray * 0x010101}, zones, fixed, ramps);
            JsonArray expected = tint.getAsJsonArray("expected");
            assertEquals(String.format("%08X", argb(alpha, expected)), String.format("%08X", out[0]), "texel " + number);
            number++;
        }
    }

    private static int argb(int alpha, JsonArray rgb) {
        return alpha << 24 | rgb.get(0).getAsInt() << 16 | rgb.get(1).getAsInt() << 8 | rgb.get(2).getAsInt();
    }
}
