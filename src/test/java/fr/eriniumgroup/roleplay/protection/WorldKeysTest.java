package fr.eriniumgroup.roleplay.protection;

import fr.eriniumgroup.roleplay.protection.adapter.WorldKeys;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/** WorldEdit Forge donne le meme nom a toutes les dimensions : la cle de region doit les separer. */
class WorldKeysTest {

    @Test
    void overworldKeepsTheLevelName() {
        assertEquals("world", WorldKeys.of("world", "minecraft:overworld"));
    }

    @Test
    void netherAndEndHaveTheirOwnKey() {
        assertEquals("world_minecraft_the_nether", WorldKeys.of("world", "minecraft:the_nether"));
        assertNotEquals(WorldKeys.of("world", "minecraft:the_nether"), WorldKeys.of("world", "minecraft:the_end"));
    }

    @Test
    void keyIsUsableAsAFolderName() {
        assertEquals("world_mod_caves_deep", WorldKeys.of("world", "mod:caves/deep"));
    }
}
