package fr.eriniumgroup.roleplay.protection;

import java.util.stream.Stream;
import com.sk89q.worldguard.protection.managers.storage.StorageException;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag.State;
import com.sk89q.worldguard.protection.managers.RegionContainerImpl;
import com.sk89q.worldguard.protection.managers.storage.RegionDatabase;
import com.sk89q.worldguard.protection.managers.storage.file.DirectoryYamlDriver;
import com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Sauvegarde des regions : relecture, numero de version, fichier abime jamais ecrase. */
class RegionStorageTest {

    @TempDir
    Path dir;

    private RegionDatabase database() {
        return new DirectoryYamlDriver(dir.toFile(), "regions.yml").get("world");
    }

    private static ProtectedRegion spawn() {
        ProtectedRegion region = new ProtectedCuboidRegion("spawn", BlockVector3.at(0, 0, 0), BlockVector3.at(5, 5, 5));
        region.setPriority(7);
        region.setFlag(Flags.SNOW_MELT, State.DENY);
        return region;
    }

    @Test
    void savedRegionsAreReloaded() throws Exception {
        database().saveAll(Set.of(spawn()));

        Set<ProtectedRegion> loaded = database().loadAll(WorldGuard.getInstance().getFlagRegistry());

        assertEquals(1, loaded.size());
        ProtectedRegion region = loaded.iterator().next();
        assertEquals("spawn", region.getId());
        assertEquals(7, region.getPriority());
        assertEquals(State.DENY, region.getFlag(Flags.SNOW_MELT));
    }

    @Test
    void savedFileHasFormatVersion1() throws Exception {
        database().saveAll(Set.of(spawn()));

        String text = Files.readString(dir.resolve("world").resolve("regions.yml"), StandardCharsets.UTF_8);

        assertTrue(text.contains("format-version: 1"), text);
    }

    @Test
    void brokenFileIsNotOverwritten() throws IOException {
        Path file = dir.resolve("world").resolve("regions.yml");
        Files.createDirectories(file.getParent());
        String broken = "regions:\n    spawn: {type: cuboid,\n";
        Files.writeString(file, broken, StandardCharsets.UTF_8);
        RegionContainerImpl container = new RegionContainerImpl(
                new DirectoryYamlDriver(dir.toFile(), "regions.yml"), WorldGuard.getInstance().getFlagRegistry());

        try {
            assertNull(container.load("world"));
            container.unloadAll();
        } finally {
            container.shutdown();
        }

        assertEquals(broken, Files.readString(file, StandardCharsets.UTF_8));
    }

    /** Fautes de frappe d'un fichier retouche a la main : un echec franc, jamais un plantage ni un monde vide. */
    @Test
    void handEditingMistakesFailTheLoad() throws IOException {
        Path file = dir.resolve("world").resolve("regions.yml");
        Files.createDirectories(file.getParent());
        assertAll(Stream.of(
                "regions:\n\tspawn: {}\n",
                "regions:\n    spawn: {type: \"cuboid}\n",
                "regions\n    spawn: 1\n",
                "spawn:\n    type: cuboid\n",
                "n'importe quoi\n",
                "regions:\n    spawn: {type: cuboid, priority: 0}\n",
                "regions:\n    spawn: {type: cubo, priority: 0}\n"
        ).map(broken -> () -> {
            Files.writeString(file, broken, StandardCharsets.UTF_8);
            assertThrows(StorageException.class,
                    () -> database().loadAll(WorldGuard.getInstance().getFlagRegistry()), broken);
        }));
    }

    @Test
    void emptyFilesLoadNoRegion() throws Exception {
        Path file = dir.resolve("world").resolve("regions.yml");
        Files.createDirectories(file.getParent());
        for (String empty : new String[] {"", "# rien\n", "regions: {}\n", "format-version: 1\nregions: {}\n"}) {
            Files.writeString(file, empty, StandardCharsets.UTF_8);
            assertTrue(database().loadAll(WorldGuard.getInstance().getFlagRegistry()).isEmpty(), empty);
        }
    }
}
