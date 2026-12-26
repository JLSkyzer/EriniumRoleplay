package fr.eriniumgroup.roleplay.character.clothing;

import javax.annotation.Nullable;

/**
 * Les vingt-deux emplacements de vêtements du pack, dans l'ordre du menu. {@link #rank()} est l'ordre de pose des calques
 * peints sur la peau : le plus grand par-dessus.
 */
public enum ClothingSlot {
    UNDERSHIRT("sous_haut", 10),
    SOCKS("chaussettes", 12),
    BOTTOMS("pantalon", 20),
    SHOES("chaussures", 24),
    TOP("haut", 30),
    BELT("ceinture", 32),
    VEST("gilet", 40),
    GLOVES("gants", 42),
    JACKET("veste", 50),
    HAT("chapeau", 60),
    HAIR_ACCESSORY("accessoire_cheveux", 58),
    GLASSES("lunettes", 56),
    EARS("oreilles", 55),
    FACE_MASK("masque", 54),
    NECKLACE("collier", 52),
    SCARF("echarpe", 48),
    BADGE("insigne", 51),
    BAG("sac", 53),
    LEFT_WRIST("poignet_gauche", 44),
    RIGHT_WRIST("poignet_droit", 45),
    RING("bague", 43),
    HIP("hanche", 46);

    private final String id;
    private final int rank;

    ClothingSlot(String id, int rank) {
        this.id = id;
        this.rank = rank;
    }

    /** L'identifiant du pack, celui du catalogue et des dossiers d'images. */
    public String id() {
        return id;
    }

    public int rank() {
        return rank;
    }

    /** La clé de traduction du nom de l'emplacement (fichiers de langue générés). */
    public String nameKey() {
        return "clothing.erinium_roleplay.slot." + id;
    }

    /** La silhouette montrée dans la case vide, sous {@code assets/erinium_roleplay/}. */
    public String emptyIconPath() {
        return "clothing/icons/empty/" + id + ".png";
    }

    @Nullable
    public static ClothingSlot byId(String id) {
        for (ClothingSlot slot : values()) {
            if (slot.id.equals(id)) {
                return slot;
            }
        }
        return null;
    }
}
