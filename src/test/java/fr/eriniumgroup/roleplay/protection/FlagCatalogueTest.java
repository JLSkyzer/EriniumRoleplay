package fr.eriniumgroup.roleplay.protection;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sk89q.worldguard.protection.flags.Flag;
import com.sk89q.worldguard.protection.flags.Flags;
import fr.eriniumgroup.roleplay.protection.logic.FlagStatus;
import fr.eriniumgroup.roleplay.protection.page.FlagMeta;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La page nomme tous les flags qui agissent, et eux seuls. */
class FlagCatalogueTest {

    private static List<JsonObject> catalogue() throws IOException {
        try (InputStream in = FlagCatalogueTest.class
                .getResourceAsStream("/assets/erinium_roleplay/html/regions/catalogue.js")) {
            assertNotNull(in, "catalogue.js absent");
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8).strip();
            String prefix = "window.CATALOGUE =";
            assertTrue(text.startsWith(prefix) && text.endsWith(";"), "forme : window.CATALOGUE = <JSON>;");
            JsonObject root = JsonParser.parseString(text.substring(prefix.length(), text.length() - 1))
                    .getAsJsonObject();
            List<JsonObject> flags = new ArrayList<>();
            for (JsonElement theme : root.getAsJsonArray("themes")) {
                assertFalse(theme.getAsJsonObject().get("nom").getAsString().isBlank());
                theme.getAsJsonObject().getAsJsonArray("flags").forEach(f -> flags.add(f.getAsJsonObject()));
            }
            return flags;
        }
    }

    private static Set<String> enforced() throws IllegalAccessException {
        Set<String> ids = new TreeSet<>();
        for (Field field : Flags.class.getFields()) {
            if (Modifier.isStatic(field.getModifiers()) && Flag.class.isAssignableFrom(field.getType())) {
                Flag<?> flag = (Flag<?>) field.get(null);
                if (FlagStatus.of(flag) == FlagStatus.ENFORCED) {
                    ids.add(flag.getName());
                }
            }
        }
        return ids;
    }

    @Test
    void namesEveryEnforcedFlagOnceAndNothingElse() throws Exception {
        Set<String> ids = new TreeSet<>();
        Set<String> names = new HashSet<>();
        for (JsonObject flag : catalogue()) {
            String id = flag.get("id").getAsString();
            String name = flag.get("nom").getAsString();
            assertTrue(ids.add(id), "identifiant en double : " + id);
            assertFalse(name.isBlank(), id);
            assertTrue(names.add(name), "nom en double : " + name);
        }
        assertEquals(enforced(), ids);
    }

    @Test
    void everyAppliedFlagHasAType() throws Exception {
        Set<String> ids = new TreeSet<>();
        for (FlagMeta.Entry entry : FlagMeta.applied()) {
            ids.add(entry.id());
            assertTrue(List.of("state", "boolean", "text", "number", "set", "choice", "location")
                    .contains(entry.type()), entry.id() + " : " + entry.type());
            assertEquals("choice".equals(entry.type()), !entry.choix().isEmpty(), entry.id());
        }
        assertEquals(enforced(), ids);
    }

    @Test
    void typesAndDefaultGroups() {
        assertEquals("nonmembers", FlagMeta.of(Flags.ENTRY).groupeDefaut());
        assertEquals("members", FlagMeta.of(Flags.SPAWN_LOC).groupeDefaut());
        assertEquals("all", FlagMeta.of(Flags.PVP).groupeDefaut());
        assertEquals("state", FlagMeta.of(Flags.PVP).type());
        assertEquals("state", FlagMeta.of(Flags.BUILD).type());
        assertEquals("text", FlagMeta.of(Flags.GREET_MESSAGE).type());
        assertEquals("number", FlagMeta.of(Flags.HEAL_AMOUNT).type());
        assertEquals("number", FlagMeta.of(Flags.MAX_HEAL).type());
        assertEquals("boolean", FlagMeta.of(Flags.NOTIFY_ENTER).type());
        assertEquals("set", FlagMeta.of(Flags.DENY_SPAWN).type());
        assertEquals("location", FlagMeta.of(Flags.TELE_LOC).type());
        assertEquals(List.of("adventure", "creative", "spectator", "survival"), FlagMeta.of(Flags.GAME_MODE).choix());
        assertEquals(List.of("clear", "rain", "thunder_storm"), FlagMeta.of(Flags.WEATHER_LOCK).choix());
    }
}
