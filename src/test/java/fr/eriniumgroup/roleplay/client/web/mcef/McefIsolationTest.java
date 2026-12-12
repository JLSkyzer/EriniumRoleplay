package fr.eriniumgroup.roleplay.client.web.mcef;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Garde d'isolation : MCEF et java-cef (org.cef) ne se chargent que du côté client.
 * Une référence depuis le code commun ferait planter le serveur dédié (ARCHITECTURE.md §3).
 */
class McefIsolationTest {

    private static final Path SOURCES = Path.of("src", "main", "java");

    @Test
    void lesSourcesMcefSontSousLePaquetClientDedie() {
        assertTrue(Files.isRegularFile(
                        SOURCES.resolve("fr/eriniumgroup/roleplay/client/web/mcef/MCEF.java")),
                "MCEF.java doit se trouver sous client/web/mcef");
    }

    @Test
    void aucuneReferenceAMcefHorsDuCodeClient() throws IOException {
        List<String> fautifs;
        try (Stream<Path> fichiers = Files.walk(SOURCES)) {
            fautifs = fichiers
                    .filter(p -> p.toString().endsWith(".java"))
                    .filter(p -> !estCoteClient(p))
                    .filter(McefIsolationTest::referenceMcef)
                    .map(Path::toString)
                    .collect(Collectors.toList());
        }
        assertTrue(fautifs.isEmpty(), "Références à MCEF/org.cef hors du code client : " + fautifs);
    }

    private static boolean estCoteClient(Path p) {
        String chemin = p.toString().replace('\\', '/');
        return chemin.contains("/roleplay/client/") || chemin.contains("/roleplay/mixin/client/");
    }

    private static boolean referenceMcef(Path p) {
        try {
            String texte = Files.readString(p);
            return texte.contains("org.cef") || texte.contains("client.web.mcef");
        } catch (IOException e) {
            throw new IllegalStateException(p.toString(), e);
        }
    }
}
