package fr.eriniumgroup.roleplay.protection;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.eriniumgroup.roleplay.client.web.RoleplayPages;
import fr.eriniumgroup.roleplay.lang.LangFiles;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * La page Cadastre ne contient aucun texte : le client lui donne un dictionnaire traduit. Ce test lit ses fichiers et
 * cherche ce qui trahit un texte écrit en dur, puis vérifie que chaque clé qu'elle demande existe dans les deux langues.
 */
class CadastrePageTextTest {

    private static final String PAGE = "/assets/erinium_roleplay/html/regions/";
    private static final String PREFIX = "cadastre.page.";
    private static final List<String> FILES = List.of("index.html", "regions.js", "catalogue.js");

    /** Ce qui trahit un texte écrit en dur, quelle que soit sa langue. */
    private static final Map<String, Pattern> RAW = Map.of(
            "lettre accentuée", Pattern.compile("[À-ÿ]"),
            "texte entre deux balises", Pattern.compile(">\\s*\\p{L}{2,}[^<>'\"{}();=]*<"),
            "attribut lu par le joueur", Pattern.compile("(?<![-\\w])(?:aria-label|placeholder|title|alt)=\"[\\p{L}]"),
            "début de phrase", Pattern.compile("['\">]\\p{Lu}\\p{Ll}+ \\p{Ll}"),
            "mot de français", Pattern.compile("(?i)['\">]\\s*(ajouter|annuler|retirer|supprimer|aucun|aucune|ici|vous|oui|non)\\b"));

    private static String read(String file) throws IOException {
        try (InputStream in = CadastrePageTextTest.class.getResourceAsStream(PAGE + file)) {
            assertTrue(in != null, "fichier de page absent : " + file);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** Les commentaires sont en français, comme tout le dépôt, et n'atteignent jamais le joueur. */
    private static String withoutComments(String text) {
        return text.replaceAll("(?s)<!--.*?-->", "").replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("(?m)(?<![:\"'])//.*$", "");
    }

    /** Les noms de classe, d'attribut {@code data-} et les valeurs comparées sont du code, jamais lus par le joueur. */
    private static String withoutIdentifiers(String text) {
        return text.replaceAll("(?:class|data-[a-z-]+)=\"[A-Za-z0-9_ .-]*\"", "").replaceAll("[!=]==\\s*'[a-z_-]*'", "");
    }

    private static Map<String, String> french() throws IOException {
        return LangFiles.load("fr_fr");
    }

    private static Map<String, String> english() throws IOException {
        return LangFiles.load("en_us");
    }

    private static List<String> missingIn(Iterable<String> keys) throws IOException {
        Map<String, String> fr = french();
        Map<String, String> en = english();
        List<String> missing = new ArrayList<>();
        for (String key : keys) {
            if (!fr.containsKey(key) || !en.containsKey(key)) {
                missing.add(key);
            }
        }
        return missing;
    }

    @Test
    void thePageHoldsNoText() throws IOException {
        List<String> found = new ArrayList<>();
        for (String file : FILES) {
            String text = withoutIdentifiers(withoutComments(read(file)));
            RAW.forEach((what, pattern) -> {
                Matcher matcher = pattern.matcher(text);
                while (matcher.find()) {
                    found.add(file + " : " + what + " « " + matcher.group() + " »");
                }
            });
        }
        assertTrue(found.isEmpty(), found.size() + " texte(s) en dur, dont : " + found.subList(0, Math.min(8, found.size())));
    }

    @Test
    void everyKeyThePageAsksForExistsInBothLanguages() throws IOException {
        Pattern key = Pattern.compile("cadastre\\.page\\.[A-Za-z0-9_.-]*");
        Set<String> used = new TreeSet<>();
        for (String file : FILES) {
            Matcher matcher = key.matcher(withoutComments(read(file)));
            while (matcher.find()) {
                used.add(matcher.group());
            }
        }
        assertTrue(used.size() > 30, "la page ne demande presque aucune clé : " + used);
        Set<String> exact = new TreeSet<>();
        for (String name : used) {
            if (name.endsWith(".")) {
                // Un préfixe complété à l'exécution : il doit au moins mener à une clé.
                assertTrue(french().keySet().stream().anyMatch(k -> k.startsWith(name)), "préfixe sans aucune clé : " + name);
            } else {
                exact.add(name);
            }
        }
        assertEquals(List.of(), missingIn(exact));
    }

    @Test
    void everyThemeAndFlagOfTheCatalogueHasAName() throws IOException {
        String text = read("catalogue.js").strip();
        JsonObject root = JsonParser.parseString(text.substring("window.CATALOGUE =".length(), text.length() - 1))
                .getAsJsonObject();
        List<String> keys = new ArrayList<>();
        for (JsonElement theme : root.getAsJsonArray("themes")) {
            keys.add(PREFIX + "theme." + theme.getAsJsonObject().get("id").getAsString());
            theme.getAsJsonObject().getAsJsonArray("flags").forEach(flag -> keys.add(PREFIX + "flag." + flag.getAsString()));
        }
        assertEquals(List.of(), missingIn(keys));
    }

    @Test
    void everyAnswerOfTheServerExistsInBothLanguages() throws IOException {
        String code = java.nio.file.Files.readString(java.nio.file.Path.of(
                "src/main/java/fr/eriniumgroup/roleplay/protection/page/RegionPageActions.java"));
        Matcher matcher = Pattern.compile("(?:msg|new Refusal|notGlobal\\(region,)\\(?\\s*\"([a-z_]+)\"").matcher(code);
        Set<String> keys = new TreeSet<>();
        while (matcher.find()) {
            keys.add("cadastre.msg." + matcher.group(1));
        }
        matcher = Pattern.compile("\"(parent_removed|parent_saved)\"").matcher(code);
        while (matcher.find()) {
            keys.add("cadastre.msg." + matcher.group(1));
        }
        assertTrue(keys.size() > 30, "réponses trouvées : " + keys);
        assertEquals(List.of(), missingIn(keys));
    }

    @Test
    void twoFlagsNeverShareAName() throws IOException {
        for (Map<String, String> language : List.of(french(), english())) {
            Set<String> names = new HashSet<>();
            language.forEach((key, value) -> {
                if (key.startsWith(PREFIX + "flag.") && !key.endsWith(".hint")) {
                    assertTrue(names.add(value), "nom de règle en double : " + value);
                }
            });
        }
    }

    @Test
    void theClientSendsThePageEveryKeyOfTheLanguageFiles() throws IOException {
        Set<String> inFiles = new TreeSet<>();
        french().keySet().stream().filter(k -> k.startsWith(PREFIX)).forEach(inFiles::add);
        assertTrue(inFiles.size() > 100, "clés de page : " + inFiles.size());
        assertEquals(inFiles, new TreeSet<>(RoleplayPages.PAGES.textKeys(PREFIX)));
    }
}
