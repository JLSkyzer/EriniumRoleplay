package fr.eriniumgroup.roleplay.protection;

import fr.eriniumgroup.roleplay.protection.logic.OwnerText;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Le message d'entrée ou de sortie écrit par un propriétaire. */
class OwnerTextTest {

    @Test
    void stripsEveryColourNotation() {
        assertEquals("Chez Tom & Léa", OwnerText.clean("&cChez Tom & Léa§k"));
        assertEquals("rouge", OwnerText.clean("`rrouge`x"));
        // Retirer un code ne doit pas en reconstituer un autre.
        assertEquals("", OwnerText.clean("&&cc"));
        assertEquals("", OwnerText.clean("§§aa"));
    }

    @Test
    void keepsItOnOneLine() {
        // Le « \n » écrit, que WorldGuard transforme en retour à la ligne, et le vrai retour.
        assertEquals("a b", OwnerText.clean("a\\nb"));
        assertEquals("a b", OwnerText.clean("a\nb"));
        assertEquals("a b", OwnerText.clean("a\r\nb"));
        assertEquals("a b", OwnerText.clean("  a\tb  "));
        // Aucune barre oblique inverse ne subsiste : rien à faire réinterpréter plus loin.
        assertEquals("n", OwnerText.clean("\\\\nn"));
    }

    @Test
    void isLimitedToOneHundredCharacters() {
        assertEquals(100, OwnerText.clean("x".repeat(500)).length());
        assertEquals("", OwnerText.clean(null));
    }
}
