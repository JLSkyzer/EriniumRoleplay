package fr.eriniumgroup.roleplay.character.clothing.look;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/** Lit un fichier de vecteurs d'essai. */
final class Vectors {

    private Vectors() {
    }

    static JsonObject read(String resource) {
        try (InputStream in = Vectors.class.getResourceAsStream(resource)) {
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
