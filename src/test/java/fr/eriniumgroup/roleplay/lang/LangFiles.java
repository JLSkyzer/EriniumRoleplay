package fr.eriniumgroup.roleplay.lang;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Lit les fichiers de langue du mod tels qu'ils sont dans le jar. */
public final class LangFiles {

    private LangFiles() {
    }

    /** Les textes d'une langue ({@code fr_fr} ou {@code en_us}), triés par clé. */
    public static Map<String, String> load(String language) throws IOException {
        try (InputStream in = LangFiles.class.getResourceAsStream("/assets/erinium_roleplay/lang/" + language + ".json")) {
            assertTrue(in != null, "fichier de langue absent : " + language);
            JsonObject json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            Map<String, String> texts = new TreeMap<>();
            json.entrySet().forEach(entry -> texts.put(entry.getKey(), entry.getValue().getAsString()));
            return texts;
        }
    }
}
