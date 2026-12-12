package fr.eriniumgroup.roleplay.protection;

import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldguard.domains.Association;
import com.sk89q.worldguard.protection.ApplicableRegionSet;
import com.sk89q.worldguard.protection.RegionResultSet;
import com.sk89q.worldguard.protection.association.Associables;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag.State;
import com.sk89q.worldguard.protection.regions.GlobalProtectedRegion;
import com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Fige la semantique des regions reprise de WorldGuard : priorite, parent, {@code __global__}, membres. Une retouche du
 * coeur (ou un import plus recent) qui la changerait doit faire echouer ces tests.
 */
class RegionSemanticsTest {

    private static ProtectedRegion region(String id, int priority) {
        ProtectedRegion region = new ProtectedCuboidRegion(id, BlockVector3.at(0, 0, 0), BlockVector3.at(10, 10, 10));
        region.setPriority(priority);
        return region;
    }

    private static ApplicableRegionSet at(ProtectedRegion global, ProtectedRegion... applicable) {
        return new RegionResultSet(new ArrayList<>(List.of(applicable)), global);
    }

    @Test
    void higherPriorityDenyBeatsLowerPriorityAllow() {
        ProtectedRegion low = region("ville", 0);
        ProtectedRegion high = region("banque", 10);
        low.setFlag(Flags.BLOCK_BREAK, State.ALLOW);
        high.setFlag(Flags.BLOCK_BREAK, State.DENY);
        assertEquals(State.DENY, at(null, low, high).queryState(null, Flags.BLOCK_BREAK));

        low.setPriority(20);
        assertEquals(State.ALLOW, at(null, low, high).queryState(null, Flags.BLOCK_BREAK));
    }

    @Test
    void equalPriorityDenyWins() {
        ProtectedRegion one = region("a", 5);
        ProtectedRegion two = region("b", 5);
        one.setFlag(Flags.TNT, State.ALLOW);
        two.setFlag(Flags.TNT, State.DENY);
        assertEquals(State.DENY, at(null, one, two).queryState(null, Flags.TNT));
    }

    @Test
    void childInheritsParentFlag() throws Exception {
        ProtectedRegion parent = region("immeuble", 0);
        ProtectedRegion child = region("appartement", 0);
        child.setParent(parent);
        parent.setFlag(Flags.BLOCK_PLACE, State.DENY);
        assertEquals(State.DENY, at(null, child).queryState(null, Flags.BLOCK_PLACE));
    }

    @Test
    void globalRegionAppliesOutsideRegions() {
        ProtectedRegion global = new GlobalProtectedRegion("__global__");
        global.setFlag(Flags.SNOW_MELT, State.DENY);
        assertEquals(State.DENY, at(global).queryState(null, Flags.SNOW_MELT));
    }

    @Test
    void regionFlagOverridesGlobal() {
        ProtectedRegion global = new GlobalProtectedRegion("__global__");
        global.setFlag(Flags.ICE_MELT, State.DENY);
        ProtectedRegion local = region("patinoire", 0);
        local.setFlag(Flags.ICE_MELT, State.ALLOW);
        assertEquals(State.ALLOW, at(global, local).queryState(null, Flags.ICE_MELT));
    }

    @Test
    void ownerCanBuildStrangerCannot() {
        ProtectedRegion home = region("maison", 0);
        assertTrue(at(null, home).testState(Associables.constant(Association.OWNER), Flags.BUILD));
        assertFalse(at(null, home).testState(Associables.constant(Association.NON_MEMBER), Flags.BUILD));
    }
}
