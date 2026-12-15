package fr.eriniumgroup.roleplay.protection;

import fr.eriniumgroup.roleplay.protection.logic.PageRequest;
import fr.eriniumgroup.roleplay.protection.logic.PageRequest.Action;
import fr.eriniumgroup.roleplay.protection.logic.PageRules;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static fr.eriniumgroup.roleplay.protection.logic.PageRules.Role.OWNER;
import static fr.eriniumgroup.roleplay.protection.logic.PageRules.Role.STAFF;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Qui a le droit de demander quoi. */
class PageRulesTest {

    private static PageRequest request(Action action, String region, Map<String, String> args) {
        return new PageRequest(action, "minecraft:overworld", region, args);
    }

    /** Une demande de propriétaire bien formée pour chaque action. */
    private static PageRequest typical(Action action) {
        return request(action, "maison", switch (action) {
            case ADD_PERSON, REMOVE_PERSON -> Map.of("role", "members", "nom", "Tom");
            case OWNER_ACCESS -> Map.of("flag", "entry", "choix", "members");
            case FLAG -> Map.of("flag", "greeting", "valeur", "Salut");
            default -> Map.of();
        });
    }

    @Test
    void staffMayAskAnything() {
        for (Action action : Action.values()) {
            assertTrue(PageRules.allowed(STAFF, false, typical(action)), action.name());
        }
    }

    @Test
    void ownerIsLimitedToHisOwnRegions() {
        for (Action action : Action.values()) {
            boolean mine = switch (action) {
                case OPEN, CLOSE, SELECT, ADD_PERSON, REMOVE_PERSON, OWNER_ACCESS, FLAG -> true;
                default -> false;
            };
            assertEquals(mine, PageRules.allowed(OWNER, true, typical(action)), action.name());
            boolean foreign = action == Action.OPEN || action == Action.CLOSE;
            assertEquals(foreign, PageRules.allowed(OWNER, false, typical(action)), "étrangère " + action);
        }
        // Changer de monde sans choisir de région n'ouvre aucun droit.
        assertTrue(PageRules.allowed(OWNER, false, request(Action.SELECT, "", Map.of())));
    }

    @Test
    void ownerCannotReachStaffSettingsThroughAllowedActions() {
        assertFalse(PageRules.allowed(OWNER, true,
                request(Action.ADD_PERSON, "maison", Map.of("role", "owners", "nom", "Tom"))));
        assertFalse(PageRules.allowed(OWNER, true, request(Action.ADD_PERSON, "maison", Map.of("nom", "Tom"))));
        assertFalse(PageRules.allowed(OWNER, true,
                request(Action.FLAG, "maison", Map.of("flag", "pvp", "valeur", "allow"))));
        assertFalse(PageRules.allowed(OWNER, true,
                request(Action.FLAG, "maison", Map.of("flag", "greeting", "valeur", "x", "groupe", "members"))));
        assertFalse(PageRules.allowed(OWNER, true, request(Action.FLAG, "maison", Map.of())));
    }
}
