package fr.eriniumgroup.roleplay.character.clothing;

import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/** Le petit catalogue d'essai, au format de celui du convertisseur. */
public final class TestClothes {

    private TestClothes() {
    }

    public static ClothingCatalog catalog() {
        try (InputStream in = TestClothes.class.getResourceAsStream("/clothing/catalogue-essai.json")) {
            return ClothingCatalog.read(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static ClothingCatalog.Piece piece(String id) {
        return catalog().piece(id).orElseThrow();
    }
}
