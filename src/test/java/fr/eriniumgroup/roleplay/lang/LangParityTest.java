package fr.eriniumgroup.roleplay.lang;

import org.junit.jupiter.api.Test;

import java.io.IOException;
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
 * Les deux fichiers de langue disent la même chose : mêmes clés, aucun texte vide, aucun texte resté dans l'autre langue,
 * mêmes emplacements d'arguments. Une clé ajoutée dans une langue seulement fait échouer ce test.
 */
class LangParityTest {

    /** Les textes qui sont les mêmes dans les deux langues parce que ce sont des noms propres ou des mots communs aux deux langues. */
    private static final Set<String> SAME_IN_BOTH = Set.of("key.categories.erinium_roleplay",
            "cadastre.page.flag.pistons", "cadastre.page.flag.tnt",
            "rg.button.flags", "rg.button.tp", "character.page.city", "character.identity.month",
            "character.option.hair.unisex.modernes.afro_01"); // mêmes mots dans les deux langues

    private static final Pattern FORMAT = Pattern.compile("%(?:\\d+\\$)?[sd]");
    private static final Pattern BRACES = Pattern.compile("\\{[a-z]+}");

    private static Map<String, String> load(String language) throws IOException {
        return LangFiles.load(language);
    }

    @Test
    void bothLanguagesHaveTheSameKeys() throws IOException {
        Set<String> fr = new TreeSet<>(load("fr_fr").keySet());
        Set<String> en = new TreeSet<>(load("en_us").keySet());
        Set<String> onlyFr = new TreeSet<>(fr);
        onlyFr.removeAll(en);
        Set<String> onlyEn = new TreeSet<>(en);
        onlyEn.removeAll(fr);
        assertTrue(onlyFr.isEmpty() && onlyEn.isEmpty(), "absentes en anglais : " + onlyFr + " ; absentes en français : " + onlyEn);
    }

    @Test
    void noTextIsEmpty() throws IOException {
        for (String language : List.of("fr_fr", "en_us")) {
            load(language).forEach((key, value) -> assertFalse(value.isBlank(), language + " : texte vide pour " + key));
        }
    }

    @Test
    void noTextIsLeftUntranslated() throws IOException {
        Map<String, String> fr = load("fr_fr");
        Map<String, String> en = load("en_us");
        List<String> same = new ArrayList<>();
        fr.forEach((key, value) -> {
            if (value.equals(en.get(key)) && !SAME_IN_BOTH.contains(key)) {
                same.add(key);
            }
        });
        assertTrue(same.isEmpty(), "même texte dans les deux langues (traduction oubliée ?) : " + same);
    }

    @Test
    void argumentsStayInTheSamePlacesInBothLanguages() throws IOException {
        Map<String, String> fr = load("fr_fr");
        Map<String, String> en = load("en_us");
        List<String> broken = new ArrayList<>();
        fr.forEach((key, value) -> {
            String other = en.get(key);
            if (other != null && !(tokens(FORMAT, value).equals(tokens(FORMAT, other))
                    && tokens(BRACES, value).equals(tokens(BRACES, other)))) {
                broken.add(key);
            }
        });
        assertTrue(broken.isEmpty(), "arguments différents entre les langues : " + broken);
    }

    /** Les textes de la page passent par {@code I18n.get} sans argument : un « % » y serait pris pour un format. */
    @Test
    void pageTextsContainNoPercentSign() throws IOException {
        for (String language : List.of("fr_fr", "en_us")) {
            load(language).forEach((key, value) -> {
                if (key.startsWith("auth.page.") || key.startsWith("cadastre.page.")) {
                    assertFalse(value.contains("%"), language + " : « % » dans " + key);
                }
            });
        }
    }

    private static List<String> tokens(Pattern pattern, String text) {
        List<String> found = new ArrayList<>();
        Matcher matcher = pattern.matcher(text);
        while (matcher.find()) {
            found.add(matcher.group());
        }
        found.sort(String::compareTo);
        return found;
    }

    @Test
    void theLoaderReadsRealFiles() throws IOException {
        assertEquals("Erinium Roleplay", load("fr_fr").get("key.categories.erinium_roleplay"));
    }
}
