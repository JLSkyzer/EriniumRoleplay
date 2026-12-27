package fr.eriniumgroup.roleplay.client.web;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Garde d'isolation : la bibliothèque des pages ({@code erinium_mcef}) et java-cef ({@code org.cef}) ne sont là que chez
 * le joueur. Un serveur dédié ne les a pas : une référence depuis le code commun le ferait planter (ARCHITECTURE.md §3).
 */
class PagesIsolationTest {

    private static final Path SOURCES = Path.of("src", "main", "java");

    @Test
    void onlyClientCodeNamesTheLibrary() throws IOException {
        List<Path> naming;
        try (Stream<Path> files = Files.walk(SOURCES)) {
            naming = files.filter(p -> p.toString().endsWith(".java")).filter(PagesIsolationTest::namesTheLibrary).toList();
        }
        // Sans ce contrôle, un nom de paquet changé dans la bibliothèque rendrait l'essai vert pour rien.
        assertFalse(naming.isEmpty(), "aucune source ne nomme la bibliothèque : le motif cherché est périmé");
        List<Path> outside = naming.stream().filter(p -> !p.toString().replace('\\', '/').contains("/client/")).toList();
        assertTrue(outside.isEmpty(), "bibliothèque des pages nommée hors du code client : " + outside);
    }

    private static boolean namesTheLibrary(Path path) {
        try {
            String text = Files.readString(path);
            return text.contains("fr.eriniumgroup.mcef") || text.contains("org.cef");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
