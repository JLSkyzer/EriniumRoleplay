package fr.eriniumgroup.roleplay.character;

import fr.eriniumgroup.roleplay.character.logic.Identity;
import fr.eriniumgroup.roleplay.character.logic.IdentityRules;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les règles de l'identité : ce que le serveur accepte, quoi que la page envoie. */
class IdentityRulesTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 24);

    private static Identity identity(String first, String last, String date, String place, int height) {
        return new Identity(first, last, date, place, height);
    }

    private static String problem(Identity identity) {
        return IdentityRules.problem(identity, TODAY).orElse("");
    }

    @Test
    void ordinaryNamesAreAccepted() {
        assertEquals("", problem(identity("Jean-Baptiste", "D'Alembert", "1990-05-12", "Saint-Étienne", 182)));
        assertEquals("", problem(identity("Zoé", "Le Gall", "2008-12-24", "Lyon", 140)));
        assertEquals("", problem(identity("Li", "Ng", "1936-12-25", "Aix", 210)));
    }

    @Test
    void namesWithAnythingElseAreRefused() {
        for (String bad : new String[]{"", "A", " Jean", "Jean ", "Jean--Paul", "-Jean", "Jean3", "<b>", "Jean§a",
                "abcdefghijklmnopqrstuvwxy", "Jean\n"}) {
            assertEquals("first_name", problem(identity(bad, "Martin", "1990-05-12", "Lyon", 170)), "[" + bad + "]");
            assertEquals("last_name", problem(identity("Paul", bad, "1990-05-12", "Lyon", 170)), "[" + bad + "]");
        }
        assertEquals("birth_place", problem(identity("Paul", "Martin", "1990-05-12", "7", 170)));
    }

    @Test
    void charactersAreAdults() {
        assertEquals("", problem(identity("Paul", "Martin", "2008-12-24", "Lyon", 170)));
        assertEquals("birth_date", problem(identity("Paul", "Martin", "2008-12-25", "Lyon", 170)));
        assertEquals("birth_date", problem(identity("Paul", "Martin", "1935-12-24", "Lyon", 170)));
        assertEquals("birth_date", problem(identity("Paul", "Martin", "1990-02-30", "Lyon", 170)));
        assertEquals("birth_date", problem(identity("Paul", "Martin", "hier", "Lyon", 170)));
        assertEquals("height", problem(identity("Paul", "Martin", "1990-05-12", "Lyon", 139)));
        assertEquals("height", problem(identity("Paul", "Martin", "1990-05-12", "Lyon", 211)));
    }

    @Test
    void theSameNameIgnoresCaseAndAccents() {
        assertEquals(IdentityRules.nameKey("Zoé", "Lefèvre"), IdentityRules.nameKey("ZOE", "lefevre"));
        assertEquals(IdentityRules.nameKey("Jean", "D'Arc"), IdentityRules.nameKey("Jean", "D’Arc"));
        assertNotEquals(IdentityRules.nameKey("Jean", "Darc"), IdentityRules.nameKey("Jeanda", "Rc"));
        assertTrue(IdentityRules.nameKey("Anne-Marie", "Roy").contains("anne"));
    }
}
