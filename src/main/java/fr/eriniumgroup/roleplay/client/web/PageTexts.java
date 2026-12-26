package fr.eriniumgroup.roleplay.client.web;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.eriniumgroup.roleplay.core.Reference;
import net.minecraft.locale.Language;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Les textes qu'une page reçoit, dans la langue du joueur : une page n'en contient aucun. La liste des clés est lue dans
 * le fichier anglais du mod (les deux langues ont les mêmes, un test le garantit) : ajouter une clé suffit, il n'y a pas
 * de liste à tenir.
 */
public final class PageTexts {

    private static final String SOURCE = "/assets/" + Reference.MOD_ID + "/lang/en_us.json";

    private PageTexts() {
    }

    /** Les clés du mod qui commencent par ce préfixe. */
    public static List<String> keys(String prefix) {
        try (InputStream in = PageTexts.class.getResourceAsStream(SOURCE)) {
            if (in == null) {
                throw new IllegalStateException("fichier de langue absent du mod : " + SOURCE);
            }
            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(reader).getAsJsonObject().keySet().stream()
                        .filter(key -> key.startsWith(prefix)).sorted().toList();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Ces clés traduites dans la langue du joueur (anglais si la sienne n'est pas fournie). Côté client seulement. */
    public static JsonObject translated(String prefix) {
        JsonObject texts = new JsonObject();
        for (String key : keys(prefix)) {
            // Le texte brut : la page remplit elle-même les %s, que I18n remplacerait par « Format error ».
            texts.addProperty(key, Language.getInstance().getOrDefault(key));
        }
        return texts;
    }
}
