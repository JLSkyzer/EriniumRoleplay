package fr.eriniumgroup.roleplay.auth;

import fr.eriniumgroup.roleplay.auth.client.AuthPageKeys;
import fr.eriniumgroup.roleplay.lang.LangFiles;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * La page de connexion ne contient aucun texte : tout vient des clés de traduction. Ce test lit ses fichiers et vérifie
 * qu'aucune lettre accentuée ni aucun mot courant n'y traîne, que chaque clé utilisée existe dans les deux langues et
 * que chaque résultat possible du serveur a son message.
 */
class AuthPageTextTest {

    private static final String PAGE = "/assets/erinium_roleplay/html/auth/";
    private static final Pattern KEY = Pattern.compile("auth\\.page\\.[a-z_]+(?:\\.[a-zA-Z_]+)*\\.?");
    private static final Pattern FRENCH_WORD = Pattern.compile(
            "\\b(le|la|les|des|pour|votre|vous|mot de passe|erreur|fermer|chargement|bienvenue|connexion|compte)\\b",
            Pattern.CASE_INSENSITIVE);

    private static String read(String file) throws IOException {
        try (InputStream in = AuthPageTextTest.class.getResourceAsStream(PAGE + file)) {
            assertTrue(in != null, "fichier de page absent : " + file);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** Le fichier sans ses commentaires : ils sont en français, comme tout le dépôt, et n'atteignent jamais le joueur. */
    private static String withoutComments(String text) {
        return text.replaceAll("(?s)<!--.*?-->", "").replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("(?m)(?<![:\"'])//.*$", "");
    }

    @Test
    void pageFilesHoldNoAccentedLetterAndNoFrenchWord() throws IOException {
        for (String file : List.of("index.html", "auth.js")) {
            String text = withoutComments(read(file));
            Matcher accent = Pattern.compile("[À-ÿ]").matcher(text);
            assertFalse(accent.find(), file + " contient une lettre accentuée : « " + (accent.find(0) ? accent.group() : "") + " »");
            Matcher word = FRENCH_WORD.matcher(text);
            assertFalse(word.find(), file + " contient un mot de français : « " + (word.find(0) ? word.group() : "") + " »");
        }
    }

    @Test
    void everyKeyThePageUsesExistsInBothLanguages() throws IOException {
        Map<String, String> fr = LangFiles.load("fr_fr");
        Map<String, String> en = LangFiles.load("en_us");
        Set<String> used = new TreeSet<>();
        for (String file : List.of("index.html", "auth.js")) {
            Matcher matcher = KEY.matcher(withoutComments(read(file)));
            while (matcher.find()) {
                used.add(matcher.group());
            }
        }
        assertFalse(used.isEmpty(), "la page n'utilise aucune clé : elle contient donc des textes en dur");
        List<String> missing = new ArrayList<>();
        for (String key : used) {
            // « auth.page.result. » seul est un préfixe, complété par le nom du résultat reçu.
            if (key.endsWith(".")) {
                continue;
            }
            if (!fr.containsKey(key) || !en.containsKey(key)) {
                missing.add(key);
            }
        }
        assertTrue(missing.isEmpty(), "clés utilisées par la page et absentes d'une langue : " + missing);
    }

    @Test
    void theKeyListSentToThePageMatchesTheLanguageFiles() throws IOException {
        Set<String> inFiles = new TreeSet<>();
        LangFiles.load("fr_fr").keySet().stream().filter(k -> k.startsWith("auth.page.")).forEach(inFiles::add);
        assertEquals(inFiles, new TreeSet<>(AuthPageKeys.ALL),
                "la liste de AuthPageKeys doit contenir exactement les clés auth.page.* des fichiers de langue");
    }

    @Test
    void everyServerResultHasAMessageInBothLanguages() throws IOException {
        Map<String, String> fr = LangFiles.load("fr_fr");
        Map<String, String> en = LangFiles.load("en_us");
        for (AuthResult result : AuthResult.values()) {
            if (result == AuthResult.OK) {
                continue; // la réussite n'affiche pas de message : la page se ferme
            }
            String key = "auth.page.result." + result.name();
            assertTrue(fr.containsKey(key) && en.containsKey(key), "pas de message pour le résultat " + result);
        }
    }

    /**
     * Sous MCEF, la touche Entrée n'envoie pas de caractère « retour chariot » : la validation implicite d'un formulaire
     * ne se déclenche pas. Le banc en jeu l'a montré ; la page doit écouter la touche elle-même (comme le cadastre).
     */
    @Test
    void enterKeySubmitsTheFormWithoutRelyingOnImplicitSubmission() throws IOException {
        assertTrue(read("auth.js").contains("'Enter'"), "auth.js n'écoute pas la touche Entrée");
    }

    @Test
    void passwordFieldsAreHiddenAndNotRemembered() throws IOException {
        String html = read("index.html");
        assertTrue(html.contains("type=\"password\""), "aucun champ de mot de passe masqué");
        assertFalse(html.contains("type=\"text\""), "un champ de texte clair : un mot de passe pourrait s'y afficher");
        assertTrue(html.contains("autocomplete=\"new-password\""), "autocomplete=new-password attendu sur les champs");
    }

    @Test
    void aFrozenPlayerHasAWayOutOfTheServer() throws IOException {
        assertTrue(read("index.html").contains("id=\"quit\""), "bouton de sortie absent de la page");
        String script = read("auth.js");
        assertTrue(script.contains("request('quit')"), "le bouton de sortie n'envoie rien au jeu");
        assertTrue(script.contains("$('#quit').hidden = free"), "la sortie ne doit se voir que tant que le joueur est gelé");
        assertTrue(AuthPageKeys.ALL.contains("auth.page.quit"));
        String client = new String(java.nio.file.Files.readAllBytes(java.nio.file.Path.of(
                "src/main/java/fr/eriniumgroup/roleplay/auth/client/AuthPage.java")), StandardCharsets.UTF_8);
        assertTrue(client.contains("case \"quit\""), "le relais ne traite pas la sortie");
    }
}
