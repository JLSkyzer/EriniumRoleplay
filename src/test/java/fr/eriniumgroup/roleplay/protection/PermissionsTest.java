package fr.eriniumgroup.roleplay.protection;

import fr.eriniumgroup.roleplay.protection.adapter.Permissions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Sans systeme de rangs : les droits de WorldGuard vont aux operateurs de niveau 2 et a personne d'autre. */
class PermissionsTest {

    @Test
    void operatorHasRegionCommands() {
        assertTrue(Permissions.has(2, "worldguard.region.define.spawn"));
        assertTrue(Permissions.has(4, "worldguard.region.flag.flags.pvp.own.spawn"));
    }

    @Test
    void playerHasNoRegionCommands() {
        assertFalse(Permissions.has(0, "worldguard.region.define.spawn"));
        assertFalse(Permissions.has(1, "worldguard.region.info.own.spawn"));
    }

    @Test
    void playerHasNoBypass() {
        assertFalse(Permissions.has(0, "worldguard.region.bypass.world"));
        assertTrue(Permissions.has(2, "worldguard.region.bypass.world"));
    }
}
