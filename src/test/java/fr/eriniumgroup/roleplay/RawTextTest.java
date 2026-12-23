package fr.eriniumgroup.roleplay;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Aucun texte en brut : ce qu'un joueur lit est une clé de traduction. Les sources des dossiers surveillés sont lues,
 * commentaires et annotations écartés ; une chaîne est un texte si elle est donnée à une méthode d'affichage, ou si
 * elle contient un espace entre deux mots ou une majuscule. Les journaux et les contrôles d'arguments sont écartés.
 */
class RawTextTest {

    private static final List<String> FOLDERS = List.of(
            "src/worldguard/java/com/sk89q/worldguard/commands/region",
            "src/worldguard/java/com/sk89q/worldguard/commands/task");

    private static final Pattern TOKEN = Pattern.compile(
            "//[^\\n]*|/\\*.*?\\*/|\"(?:\\\\.|[^\"\\\\\\n])*\"|'(?:\\\\.|[^'\\\\])+'", Pattern.DOTALL);
    private static final Pattern SHOWN = Pattern.compile("(TextComponent\\.of|TextComponent\\.builder|\\.print|\\.printError"
            + "|\\.printDebug|\\.printRaw|Format\\.wrap|CommandException|\\.onSuccess|\\.onFailure|\\.sendMessageAfterDelay)\\($");
    private static final Pattern WORD = Pattern.compile("\\p{L}{2,}");
    private static final Pattern PROSE = Pattern.compile("\\p{L} +\\p{L}|\\p{Lu}");
    private static final Pattern IGNORED_LINE = Pattern.compile("\\blog\\.|LOGGER|getLogger|logger\\.|checkNotNull|checkArgument"
            + "|checkState|IllegalArgumentException|IllegalStateException|UnsupportedOperationException|\\.log\\(|getSimpleName\\(\\)");

    @Test
    void noPlayerTextIsWrittenInTheSources() {
        List<String> found = new ArrayList<>();
        for (String folder : FOLDERS) {
            try (Stream<Path> files = Files.walk(Path.of(folder))) {
                files.filter(path -> path.toString().endsWith(".java")).sorted().forEach(path -> read(path, found));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        assertEquals("", String.join("\n", found), found.size() + " textes bruts");
    }

    private static void read(Path path, List<String> found) {
        String source;
        try {
            source = withoutAnnotations(Files.readString(path, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        Matcher tokens = TOKEN.matcher(source);
        while (tokens.find()) {
            String token = tokens.group();
            if (!token.startsWith("\"")) {
                continue;
            }
            String text = token.substring(1, token.length() - 1);
            int lineStart = source.lastIndexOf('\n', tokens.start()) + 1;
            int lineEnd = source.indexOf('\n', tokens.end());
            String line = source.substring(lineStart, lineEnd < 0 ? source.length() : lineEnd);
            if (!WORD.matcher(text).find() || text.startsWith("/") || text.startsWith("https://")
                    || IGNORED_LINE.matcher(line).find()) {
                continue;
            }
            boolean shown = SHOWN.matcher(source.substring(lineStart, tokens.start())).find();
            if (shown || PROSE.matcher(text).find()) {
                int number = (int) source.substring(0, tokens.start()).chars().filter(c -> c == '\n').count() + 1;
                found.add(path.getFileName() + ":" + number + " " + token);
            }
        }
    }

    /** {@code @Command(...)} et les autres annotations à arguments ne sont pas des textes affichés ; les lignes restent. */
    private static String withoutAnnotations(String source) {
        StringBuilder kept = new StringBuilder(source);
        Matcher annotation = Pattern.compile("(?m)^\\s*@\\w+\\(").matcher(source);
        while (annotation.find()) {
            int depth = 1;
            int i = annotation.end();
            boolean quoted = false;
            for (; i < source.length() && depth > 0; i++) {
                char c = source.charAt(i);
                if (quoted) {
                    if (c == '\\') {
                        i++;
                    } else if (c == '"') {
                        quoted = false;
                    }
                } else if (c == '"') {
                    quoted = true;
                } else if (c == '(') {
                    depth++;
                } else if (c == ')') {
                    depth--;
                }
            }
            for (int j = annotation.start(); j < i; j++) {
                if (kept.charAt(j) != '\n') {
                    kept.setCharAt(j, ' ');
                }
            }
        }
        return kept.toString();
    }
}
