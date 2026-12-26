package fr.eriniumgroup.roleplay.character.clothing;

import fr.eriniumgroup.roleplay.character.clothing.ClothingCatalog.Piece;
import fr.eriniumgroup.roleplay.character.clothing.logic.WearRules;
import fr.eriniumgroup.roleplay.character.clothing.logic.WearRules.Reason;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static fr.eriniumgroup.roleplay.character.clothing.TestClothes.piece;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WearRulesTest {

    private static Map<ClothingSlot, Piece> worn(String... ids) {
        Map<ClothingSlot, Piece> map = new EnumMap<>(ClothingSlot.class);
        for (String id : ids) {
            map.put(piece(id).slot(), piece(id));
        }
        return map;
    }

    private static Reason refusal(Map<ClothingSlot, Piece> worn, String id, String sex) {
        Piece piece = piece(id);
        return WearRules.canWear(worn, piece, piece.slot(), sex).map(WearRules.Refusal::reason).orElse(null);
    }

    @Test
    void aPieceGoesOnlyInItsSlot() {
        assertEquals(Reason.WRONG_SLOT,
                WearRules.canWear(worn(), piece("haut/tee"), ClothingSlot.HAT, "m").orElseThrow().reason());
        assertTrue(WearRules.canWear(worn(), piece("haut/tee"), ClothingSlot.TOP, "m").isEmpty());
    }

    @Test
    void theOtherSexIsRefusedButNotWithoutCharacter() {
        assertEquals(Reason.WRONG_SEX, refusal(worn(), "haut/robe", "m"));
        assertEquals(null, refusal(worn(), "haut/robe", "f"));
        assertEquals(null, refusal(worn(), "haut/robe", null));
    }

    @Test
    void anOccupiedSlotIsRefusedBothWays() {
        WearRules.Refusal refusal = WearRules.canWear(worn("haut/robe"), piece("pantalon/jean"), ClothingSlot.BOTTOMS,
                "f").orElseThrow();
        assertEquals(Reason.OCCUPIED, refusal.reason());
        assertEquals("haut/robe", refusal.blocker().id());
        assertEquals("clothing.refusal.occupied", refusal.key());
        assertEquals(Reason.OCCUPIED, refusal(worn("pantalon/jean"), "haut/robe", "f"));
    }

    @Test
    void incompatibleSlotsAreRefusedBothWays() {
        assertEquals(Reason.INCOMPATIBLE, refusal(worn("gilet/gros"), "veste/manteau", "m"));
        assertEquals(Reason.INCOMPATIBLE, refusal(worn("veste/manteau"), "gilet/gros", "m"));
    }

    @Test
    void conflictingPiecesAreRefusedBothWays() {
        assertEquals(Reason.CONFLICT, refusal(worn("chaussures/bottes"), "pantalon/patte", "m"));
        assertEquals(Reason.CONFLICT, refusal(worn("pantalon/patte"), "chaussures/bottes", "m"));
        assertEquals(null, refusal(worn("pantalon/jean"), "chaussures/bottes", "m"));
    }

    @Test
    void thePieceAlreadyInTheSlotDoesNotCount() {
        // Échanger deux pièces du même emplacement est un geste du joueur : la robe portée ne s'oppose pas à un tee-shirt.
        assertEquals(null, refusal(worn("haut/robe"), "haut/tee", "f"));
    }

    @Test
    void hiddenSlotsFollowThePackRule() {
        assertEquals(Set.of(ClothingSlot.SOCKS, ClothingSlot.BELT),
                WearRules.hidden(worn("chaussures/bottes", "chaussettes/mi", "haut/tee", "ceinture/cuir")));
        // La ceinture de mode se porte sur le haut : il ne la cache pas.
        assertEquals(Set.of(), WearRules.hidden(worn("haut/tee", "ceinture/noeud")));
    }

    @Test
    void drawnPiecesAreSortedByRank() {
        List<String> drawn = WearRules.drawn(worn("veste/manteau", "chaussettes/mi", "haut/tee", "chaussures/bottes",
                "pantalon/jean", "ceinture/cuir")).stream().map(Piece::id).toList();
        assertEquals(List.of("pantalon/jean", "chaussures/bottes", "haut/tee", "veste/manteau"), drawn);
    }
}
