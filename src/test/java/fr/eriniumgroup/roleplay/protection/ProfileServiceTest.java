package fr.eriniumgroup.roleplay.protection;

import fr.eriniumgroup.roleplay.protection.adapter.ForgeProfileService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Noms des joueurs deja vus : jamais d'appel a Mojang, un nom inconnu rend null. */
class ProfileServiceTest {

    private static final UUID ALICE = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID BOB = UUID.fromString("22222222-2222-2222-2222-222222222222");

    @TempDir
    Path dir;

    private ForgeProfileService withUserCache(String json) throws IOException {
        Path file = dir.resolve("usercache.json");
        Files.writeString(file, json, StandardCharsets.UTF_8);
        return new ForgeProfileService(file);
    }

    private static String entry(String name, UUID id) {
        return "[{\"name\":\"" + name + "\",\"uuid\":\"" + id + "\",\"expiresOn\":\"2027-01-12 20:00:00 +0100\"}]";
    }

    @Test
    void nameFromUserCacheIsFoundWhateverTheCase() throws Exception {
        ForgeProfileService service = withUserCache(entry("Alice", ALICE));

        assertEquals(ALICE, service.findByName("alice").getUniqueId());
        assertEquals("Alice", service.findByUuid(ALICE).getName());
    }

    @Test
    void connectedPlayerWinsOverTheFile() throws Exception {
        ForgeProfileService service = withUserCache(entry("Alice", ALICE));

        service.remember(BOB, "Alice");

        assertEquals(BOB, service.findByName("Alice").getUniqueId());
    }

    @Test
    void unknownNameIsNull() throws Exception {
        assertNull(withUserCache(entry("Alice", ALICE)).findByName("Carole"));
        assertNull(new ForgeProfileService(dir.resolve("absent.json")).findByName("Carole"));
        assertNull(withUserCache("pas du json {").findByName("Alice"));
    }
}
