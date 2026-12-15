package fr.eriniumgroup.roleplay.protection;

import fr.eriniumgroup.roleplay.protection.logic.PageRequest;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Ce que le serveur accepte de lire d'une page. */
class PageRequestTest {

    @Test
    void readsActionWorldRegionAndArguments() {
        PageRequest request = PageRequest.parse("{\"a\":\"add_person\",\"monde\":\"minecraft:overworld\","
                + "\"region\":\"mairie\",\"role\":\"members\",\"nom\":\"Léa\"}").orElseThrow();
        assertEquals(PageRequest.Action.ADD_PERSON, request.action());
        assertEquals("minecraft:overworld", request.monde());
        assertEquals("mairie", request.region());
        assertEquals(Map.of("role", "members", "nom", "Léa"), request.args());
        PageRequest open = PageRequest.parse("{\"a\":\"open\"}").orElseThrow();
        assertEquals("", open.monde());
        assertEquals("", open.region());
    }

    @Test
    void refusesEverythingElse() {
        for (String bad : List.of("", "[]", "{}", "null", "{\"a\":", "{\"a\":\"format_c\"}", "{\"a\":\"OPEN\"}",
                "{\"a\":\"open\",\"x\":1}", "{\"a\":\"open\",\"x\":{\"y\":\"z\"}}", "{\"a\":\"open\",\"x\":null}",
                "{\"a\":\"flag\",\"valeur\":\"" + "x".repeat(600) + "\"}", "x".repeat(5000),
                "[".repeat(2000), "{\"a\":".repeat(700))) {
            assertTrue(PageRequest.parse(bad).isEmpty(), bad.substring(0, Math.min(60, bad.length())));
        }
        assertTrue(PageRequest.parse(null).isEmpty());
    }
}
