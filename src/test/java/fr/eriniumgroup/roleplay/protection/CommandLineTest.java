package fr.eriniumgroup.roleplay.protection;

import com.sk89q.minecraft.util.commands.CommandContext;
import fr.eriniumgroup.roleplay.protection.command.RegionCommandBridge;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La ligne saisie, telle que le decoupage la donne au lecteur de commandes de WorldGuard. */
class CommandLineTest {

    private static CommandContext parse(String line, Character... valueFlags) throws Exception {
        String[] words = RegionCommandBridge.split(line);
        String[] withName = new String[words.length + 1];
        withName[0] = "rg";
        System.arraycopy(words, 0, withName, 1, words.length);
        return new CommandContext(withName, Set.of(valueFlags));
    }

    @Test
    void splitsOnSpacesAndIgnoresTheEnds() {
        assertArrayEquals(new String[]{"define", "-g", "spawn"}, RegionCommandBridge.split("  define -g spawn  "));
        assertArrayEquals(new String[0], RegionCommandBridge.split("   "));
    }

    @Test
    void booleanFlagsAreSeenAsFlags() throws Exception {
        CommandContext context = parse("define -g spawn");

        assertTrue(context.hasFlag('g'));
        assertEquals("spawn", context.getString(1));
    }

    @Test
    void flagValueKeepsItsWords() throws Exception {
        assertEquals("Bienvenue en ville", parse("flag spawn greeting Bienvenue en ville").getJoinedStrings(3));
    }

    @Test
    void quotedTextKeepsDoubleSpaces() throws Exception {
        assertEquals("Bienvenue  en ville", parse("flag spawn greeting \"Bienvenue  en ville\"").getString(3));
    }

    @Test
    void unfinishedQuoteDoesNotCrash() throws Exception {
        assertEquals("\"Bienvenue en ville", parse("flag spawn greeting \"Bienvenue  en ville").getJoinedStrings(3));
        assertEquals("L'hotel est ouvert", parse("flag spawn greeting L'hotel  est ouvert").getJoinedStrings(3));
    }

    @Test
    void worldFlagTakesItsValue() throws Exception {
        CommandContext context = parse("flag __global__ -w world_minecraft_the_nether snow-melt deny", 'w');

        assertEquals("world_minecraft_the_nether", context.getFlag('w'));
        assertEquals("__global__", context.getString(1));
        assertEquals("deny", context.getString(3));
    }
}
