package fr.eriniumgroup.roleplay.protection;

import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.RegionGroup;
import com.sk89q.worldguard.protection.flags.StateFlag;
import fr.eriniumgroup.roleplay.protection.logic.OwnerAccess;
import org.junit.jupiter.api.Test;

import java.util.List;

import static fr.eriniumgroup.roleplay.protection.logic.OwnerAccess.Choice.EVERYONE;
import static fr.eriniumgroup.roleplay.protection.logic.OwnerAccess.Choice.MEMBERS;
import static fr.eriniumgroup.roleplay.protection.logic.OwnerAccess.Choice.OTHER;
import static fr.eriniumgroup.roleplay.protection.logic.OwnerAccess.Choice.UNSET;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Ce qu'un propriétaire voit et peut changer sur les accès de sa région. */
class OwnerAccessTest {

    @Test
    void offersOnlyEntryUseAndChests() {
        assertEquals(List.of(Flags.ENTRY, Flags.USE, Flags.CHEST_ACCESS), OwnerAccess.FLAGS);
        assertEquals(RegionGroup.NON_MEMBERS, OwnerAccess.denyGroup());
    }

    @Test
    void readsWhatIsSetWithTheFlagDefaultGroup() {
        assertEquals(MEMBERS, OwnerAccess.choice(Flags.ENTRY, StateFlag.State.DENY, null));
        assertEquals(OTHER, OwnerAccess.choice(Flags.CHEST_ACCESS, StateFlag.State.DENY, null));
        assertEquals(MEMBERS, OwnerAccess.choice(Flags.CHEST_ACCESS, StateFlag.State.DENY, RegionGroup.NON_MEMBERS));
        assertEquals(EVERYONE, OwnerAccess.choice(Flags.USE, StateFlag.State.ALLOW, null));
        // « Autorisé » sans préciser pour qui : le groupe propre à l'entrée (non-membres) laisse tout le monde entrer.
        assertEquals(EVERYONE, OwnerAccess.choice(Flags.ENTRY, StateFlag.State.ALLOW, null));
        assertEquals(EVERYONE, OwnerAccess.choice(Flags.USE, StateFlag.State.ALLOW, RegionGroup.ALL));
        assertEquals(OTHER, OwnerAccess.choice(Flags.USE, StateFlag.State.ALLOW, RegionGroup.OWNERS));
        assertEquals(OTHER, OwnerAccess.choice(Flags.ENTRY, StateFlag.State.DENY, RegionGroup.ALL));
        assertEquals(UNSET, OwnerAccess.choice(Flags.USE, null, null));
    }

    @Test
    void staffSettingsAreLocked() {
        assertTrue(OwnerAccess.locked(OTHER, false));
        assertTrue(OwnerAccess.locked(UNSET, true));
        assertTrue(OwnerAccess.locked(MEMBERS, true));
        assertFalse(OwnerAccess.locked(MEMBERS, false));
        assertFalse(OwnerAccess.locked(EVERYONE, false));
        assertFalse(OwnerAccess.locked(UNSET, false));
    }
}
