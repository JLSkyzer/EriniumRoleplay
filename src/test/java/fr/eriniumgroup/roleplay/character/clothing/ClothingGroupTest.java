package fr.eriniumgroup.roleplay.character.clothing;

import fr.eriniumgroup.roleplay.character.clothing.ClothingCatalog.Piece;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les onglets créatifs, qui se partagent les 1300 vêtements par partie du corps, et les images des objets. */
class ClothingGroupTest {

    private final ClothingCatalog catalog = ClothingCatalog.get();

    @Test
    void everySlotBelongsToExactlyOneGroup() {
        List<ClothingSlot> seen = new ArrayList<>();
        for (ClothingGroup group : ClothingGroup.values()) {
            seen.addAll(group.slots());
        }
        assertEquals(ClothingSlot.values().length, seen.size());
        for (ClothingSlot slot : ClothingSlot.values()) {
            assertTrue(seen.contains(slot), slot.id());
            assertTrue(ClothingGroup.of(slot).slots().contains(slot), slot.id());
        }
    }

    /** Aucun onglet ne doit redevenir une liste interminable. */
    @Test
    void noGroupHoldsMoreThanABigThirdOfTheVariants() {
        int all = catalog.pieces().stream().mapToInt(piece -> piece.variants().size()).sum();
        for (ClothingGroup group : ClothingGroup.values()) {
            int count = catalog.pieces().stream().filter(piece -> ClothingGroup.of(piece.slot()) == group)
                    .mapToInt(piece -> piece.variants().size()).sum();
            assertTrue(count > 0 && count <= all * 2 / 5, group + " : " + count + " sur " + all);
        }
    }

    @Test
    void everyColourOfEveryPieceHasItsIcon() {
        List<String> missing = new ArrayList<>();
        for (Piece piece : catalog.pieces()) {
            for (int variant = 0; variant < piece.variants().size(); variant++) {
                if (!present(piece.iconPath(variant))) {
                    missing.add(piece.iconPath(variant));
                }
            }
        }
        assertEquals(List.of(), missing);
    }

    @Test
    void everySlotHasItsSilhouette() {
        for (ClothingSlot slot : ClothingSlot.values()) {
            assertTrue(present(slot.emptyIconPath()), slot.emptyIconPath());
        }
    }

    private static boolean present(String path) {
        return !path.isEmpty() && ClothingGroupTest.class.getResource("/assets/erinium_roleplay/" + path) != null;
    }
}
