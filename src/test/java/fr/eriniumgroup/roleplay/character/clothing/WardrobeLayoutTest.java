package fr.eriniumgroup.roleplay.character.clothing;

import fr.eriniumgroup.roleplay.character.clothing.menu.WardrobeLayout;
import fr.eriniumgroup.roleplay.character.clothing.menu.WardrobeLayout.Box;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La disposition de la garde-robe : tout tient dans la plus petite interface, rien ne se recouvre, de la tête aux pieds. */
class WardrobeLayoutTest {

    /** La plus petite interface que le jeu propose. */
    private static final int SMALLEST_WIDTH = 320;
    private static final int SMALLEST_HEIGHT = 240;

    private static final Box PANEL = new Box(0, 0, WardrobeLayout.WIDTH, WardrobeLayout.HEIGHT);

    private static final ClothingSlot[] CLOTHES = {ClothingSlot.HAT, ClothingSlot.SCARF, ClothingSlot.UNDERSHIRT,
            ClothingSlot.TOP, ClothingSlot.VEST, ClothingSlot.JACKET, ClothingSlot.BELT, ClothingSlot.GLOVES,
            ClothingSlot.BOTTOMS, ClothingSlot.SOCKS, ClothingSlot.SHOES};

    /** Tout ce qui se clique ou se regarde dans le panneau, par nom. */
    private static Map<String, Box> everything() {
        Map<String, Box> boxes = new LinkedHashMap<>();
        for (ClothingSlot slot : ClothingSlot.values()) {
            boxes.put(slot.id(), WardrobeLayout.slot(slot).box());
        }
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                boxes.put("inventaire " + row + "," + column, WardrobeLayout.inventory(row, column).box());
            }
        }
        for (int column = 0; column < 9; column++) {
            boxes.put("barre " + column, WardrobeLayout.hotbar(column).box());
        }
        boxes.put("aperçu", WardrobeLayout.PREVIEW);
        boxes.put("retour", WardrobeLayout.RETURN_BUTTON);
        return boxes;
    }

    @Test
    void thePanelFitsTheSmallestInterface() {
        assertTrue(WardrobeLayout.WIDTH <= SMALLEST_WIDTH - 4, "largeur " + WardrobeLayout.WIDTH);
        assertTrue(WardrobeLayout.HEIGHT <= SMALLEST_HEIGHT - 4, "hauteur " + WardrobeLayout.HEIGHT);
    }

    @Test
    void everythingStaysInsideThePanel() {
        everything().forEach((name, box) -> assertTrue(box.within(PANEL), name + " dépasse : " + box));
    }

    @Test
    void nothingOverlaps() {
        List<Map.Entry<String, Box>> boxes = new ArrayList<>(everything().entrySet());
        List<String> overlapping = new ArrayList<>();
        for (int i = 0; i < boxes.size(); i++) {
            for (int j = i + 1; j < boxes.size(); j++) {
                if (boxes.get(i).getValue().overlaps(boxes.get(j).getValue())) {
                    overlapping.add(boxes.get(i).getKey() + " / " + boxes.get(j).getKey());
                }
            }
        }
        assertEquals(List.of(), overlapping);
    }

    @Test
    void clothesAreLeftOfThePreviewAndAccessoriesRightOfIt() {
        List<ClothingSlot> clothes = Arrays.asList(CLOTHES);
        for (ClothingSlot slot : ClothingSlot.values()) {
            Box box = WardrobeLayout.slot(slot).box();
            boolean left = box.x() + box.width() <= WardrobeLayout.PREVIEW.x();
            boolean right = box.x() >= WardrobeLayout.PREVIEW.x() + WardrobeLayout.PREVIEW.width();
            assertTrue(clothes.contains(slot) ? left : right, slot.id() + " du mauvais côté : " + box);
        }
    }

    @Test
    void slotsGoFromHeadToToe() {
        below(ClothingSlot.HAT, ClothingSlot.TOP);
        below(ClothingSlot.TOP, ClothingSlot.JACKET);
        below(ClothingSlot.JACKET, ClothingSlot.BELT);
        below(ClothingSlot.BELT, ClothingSlot.BOTTOMS);
        below(ClothingSlot.BOTTOMS, ClothingSlot.SHOES);
        below(ClothingSlot.HAIR_ACCESSORY, ClothingSlot.EARS);
        below(ClothingSlot.GLASSES, ClothingSlot.NECKLACE);
        below(ClothingSlot.NECKLACE, ClothingSlot.BAG);
        below(ClothingSlot.BAG, ClothingSlot.LEFT_WRIST);
        below(ClothingSlot.LEFT_WRIST, ClothingSlot.RING);
        assertEquals(WardrobeLayout.slot(ClothingSlot.SOCKS).y(), WardrobeLayout.slot(ClothingSlot.SHOES).y());
    }

    /** Le personnage nous fait face : son poignet droit est à notre gauche. */
    @Test
    void wristsAreAsOnTheCharacterSeenFromTheFront() {
        assertEquals(WardrobeLayout.slot(ClothingSlot.LEFT_WRIST).y(), WardrobeLayout.slot(ClothingSlot.RIGHT_WRIST).y());
        assertTrue(WardrobeLayout.slot(ClothingSlot.RIGHT_WRIST).x() < WardrobeLayout.slot(ClothingSlot.LEFT_WRIST).x());
    }

    /** Des pieds au haut d'un chapeau (2,2 blocs), le personnage tient dans son cadre. */
    @Test
    void theCharacterAndItsHatFitThePreview() {
        Box preview = WardrobeLayout.PREVIEW;
        int scale = WardrobeLayout.previewScale();
        int feet = WardrobeLayout.previewFeet();
        assertTrue(scale >= 45, "personnage trop petit : " + scale);
        assertTrue(feet <= preview.y() + preview.height() - 3, "pieds coupés : " + feet);
        assertTrue(feet - Math.round(2.2f * scale) >= preview.y(), "tête coupée : " + feet + " - 2,2 x " + scale);
    }

    private static void below(ClothingSlot above, ClothingSlot under) {
        assertTrue(WardrobeLayout.slot(above).y() < WardrobeLayout.slot(under).y(),
                above.id() + " devrait être au-dessus de " + under.id());
    }
}
