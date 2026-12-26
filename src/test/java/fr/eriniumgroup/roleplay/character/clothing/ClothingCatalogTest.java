package fr.eriniumgroup.roleplay.character.clothing;

import fr.eriniumgroup.roleplay.character.clothing.ClothingCatalog.HairRule;
import fr.eriniumgroup.roleplay.character.clothing.ClothingCatalog.Piece;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClothingCatalogTest {

    @Test
    void readsEveryFieldOfAPiece() {
        Piece dress = TestClothes.piece("haut/robe");
        assertEquals(ClothingSlot.TOP, dress.slot());
        assertEquals(Set.of(ClothingSlot.BOTTOMS), dress.occupies());
        assertEquals(List.of("f"), dress.sexes());
        assertEquals(List.of("satin"), dress.materials());
        assertEquals(Set.of(ClothingSlot.BELT), dress.hides());
        assertTrue(dress.hidesUnderwear());
        assertFalse(dress.over());
        assertEquals("clothing.erinium_roleplay.piece.haut.robe", dress.nameKey());
        assertNull(dress.skirt());
        Piece tee = TestClothes.piece("haut/tee");
        assertEquals(2, tee.variants().size());
        assertEquals("clothing.erinium_roleplay.variant.red", tee.variants().get(1).key());
        assertEquals(List.of("#C81E28"), tee.variants().get(1).colors());
        assertEquals(0, tee.clampVariant(7));
        assertEquals(Set.of(ClothingSlot.JACKET), TestClothes.piece("gilet/gros").incompatible());
        assertEquals(Set.of("chaussures/bottes"), TestClothes.piece("pantalon/patte").conflicts());
        assertNotNull(TestClothes.piece("pantalon/jupe").skirt());
        assertEquals(8.0, TestClothes.piece("pantalon/jupe").skirt().flare());
    }

    @Test
    void readsTheHairRules() {
        assertEquals(HairRule.KEEP, TestClothes.piece("haut/tee").hair());
        assertEquals(HairRule.HIDE, TestClothes.piece("chapeau/casque").hair());
        assertEquals(new HairRule(HairRule.Mode.CUT, 29.5, 0.2), TestClothes.piece("chapeau/casquette").hair());
    }

    @Test
    void readsOutfits() {
        ClothingCatalog.Outfit outfit = TestClothes.catalog().outfit("T1").orElseThrow();
        assertEquals(List.of(new Worn("haut/tee", 1), new Worn("pantalon/jean", 0)), outfit.pieces());
        assertEquals("clothing.erinium_roleplay.outfit.T1", outfit.nameKey());
    }

    @Test
    void theSlotsOfTheEnumCoverThePack() {
        assertEquals(22, ClothingSlot.values().length);
        for (ClothingSlot slot : ClothingSlot.values()) {
            assertEquals(slot, ClothingSlot.byId(slot.id()));
        }
    }
}
