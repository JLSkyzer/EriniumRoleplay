package fr.eriniumgroup.roleplay.character.clothing.look;

import fr.eriniumgroup.roleplay.character.clothing.ClothingSlot;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Une pièce d'armure masque les volumes de vêtements du membre qu'elle couvre. */
class ArmorCoverTest {

    @Test
    void helmetAndChestplateHideTheirLimbs() {
        assertTrue(ArmorCover.hides(Bone.HEAD, ClothingSlot.HAT, true, false, false, false));
        assertFalse(ArmorCover.hides(Bone.BODY, ClothingSlot.TOP, true, false, false, false));
        for (Bone bone : new Bone[]{Bone.BODY, Bone.RIGHT_ARM, Bone.LEFT_ARM}) {
            assertTrue(ArmorCover.hides(bone, ClothingSlot.JACKET, false, true, false, false), bone.name());
        }
        assertFalse(ArmorCover.hides(Bone.RIGHT_LEG, ClothingSlot.BOTTOMS, false, true, false, false));
    }

    @Test
    void leggingsHideLegsAndSkirtsButNotShoes() {
        for (Bone bone : new Bone[]{Bone.RIGHT_LEG, Bone.LEFT_LEG, Bone.SKIRT_FRONT, Bone.SKIRT_BACK}) {
            assertTrue(ArmorCover.hides(bone, ClothingSlot.BOTTOMS, false, false, true, false), bone.name());
        }
        assertFalse(ArmorCover.hides(Bone.RIGHT_LEG, ClothingSlot.SHOES, false, false, true, false));
        assertFalse(ArmorCover.hides(Bone.BODY, ClothingSlot.BOTTOMS, false, false, true, false));
    }

    @Test
    void bootsHideShoesAndSocksOnly() {
        assertTrue(ArmorCover.hides(Bone.RIGHT_LEG, ClothingSlot.SHOES, false, false, false, true));
        assertTrue(ArmorCover.hides(Bone.LEFT_LEG, ClothingSlot.SOCKS, false, false, false, true));
        assertFalse(ArmorCover.hides(Bone.LEFT_LEG, ClothingSlot.BOTTOMS, false, false, false, true));
    }
}
