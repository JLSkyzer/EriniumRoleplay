package fr.eriniumgroup.roleplay.core;

import fr.eriniumgroup.roleplay.core.rights.Nodes;
import org.junit.jupiter.api.Test;

import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NodesTest {

    /** La forme qu'exige erinium_rank_renewed (PermissionKey), sous peine d'exception. */
    private static final Pattern ACCEPTED = Pattern.compile("[a-z0-9_]+(\\.[a-z0-9_]+)*");

    @Test
    void anAcceptedNodeIsUnchanged() {
        assertEquals("worldguard.region.bypass.world_nether", Nodes.safe("worldguard.region.bypass.world_nether"));
    }

    @Test
    void regionNamesAreMadeAcceptable() {
        assertEquals("worldguard.region.info.own.ma_place_2", Nodes.safe("worldguard.region.info.own.Ma-Place'2"));
        assertEquals("worldguard.region.info.own.__global__", Nodes.safe("worldguard.region.info.own.__global__"));
    }

    @Test
    void emptySegmentsDisappear() {
        for (String raw : new String[] {"a..b", ".a.b.", "a.b.", "...", "", "é.è", "a.+.b"}) {
            String safe = Nodes.safe(raw);
            assertTrue(ACCEPTED.matcher(safe).matches(), raw + " -> " + safe);
        }
        assertEquals("a.b", Nodes.safe(".a..b."));
    }
}
