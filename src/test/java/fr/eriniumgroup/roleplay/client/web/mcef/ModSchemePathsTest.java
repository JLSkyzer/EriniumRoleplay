package fr.eriniumgroup.roleplay.client.web.mcef;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ModSchemePathsTest {

    /** Un ClassLoader n'accepte pas de nom de ressource commencant par « / » (il renvoie null). */
    @Test
    void laRessourceSeCherchePasSansBarreInitiale() {
        assertEquals("assets/erinium_roleplay/html/dev/raf.html", ModSchemePaths.resourcePath("erinium_roleplay", "dev/raf.html"));
    }

    @Test
    void lesNomsSontMisEnMinuscules() {
        assertEquals("assets/erinium_roleplay/html/dev/raf.html", ModSchemePaths.resourcePath("Erinium_Roleplay", "Dev/RAF.html"));
    }
}
