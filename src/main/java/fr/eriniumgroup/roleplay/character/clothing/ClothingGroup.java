package fr.eriniumgroup.roleplay.character.clothing;

import java.util.List;
import java.util.Locale;

/** Les onglets créatifs des vêtements : près de 1300 coloris, partagés par partie du corps, de la tête aux pieds. */
public enum ClothingGroup {
    HEAD(ClothingSlot.HAT, ClothingSlot.HAIR_ACCESSORY, ClothingSlot.GLASSES, ClothingSlot.FACE_MASK,
            ClothingSlot.EARS),
    TORSO(ClothingSlot.UNDERSHIRT, ClothingSlot.TOP, ClothingSlot.VEST, ClothingSlot.JACKET),
    LEGS(ClothingSlot.BELT, ClothingSlot.BOTTOMS, ClothingSlot.SOCKS, ClothingSlot.SHOES),
    ACCESSORIES(ClothingSlot.SCARF, ClothingSlot.NECKLACE, ClothingSlot.BADGE, ClothingSlot.BAG, ClothingSlot.HIP,
            ClothingSlot.GLOVES, ClothingSlot.LEFT_WRIST, ClothingSlot.RIGHT_WRIST, ClothingSlot.RING);

    private final List<ClothingSlot> slots;

    ClothingGroup(ClothingSlot... slots) {
        this.slots = List.of(slots);
    }

    public List<ClothingSlot> slots() {
        return slots;
    }

    /** L'identifiant de l'onglet : {@code clothing_head}… */
    public String tabName() {
        return "clothing_" + name().toLowerCase(Locale.ROOT);
    }

    public static ClothingGroup of(ClothingSlot slot) {
        for (ClothingGroup group : values()) {
            if (group.slots.contains(slot)) {
                return group;
            }
        }
        throw new IllegalStateException("emplacement sans onglet : " + slot.id());
    }
}
