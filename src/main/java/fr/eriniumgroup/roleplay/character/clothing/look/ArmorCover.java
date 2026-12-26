package fr.eriniumgroup.roleplay.character.clothing.look;

import fr.eriniumgroup.roleplay.character.clothing.ClothingSlot;

/**
 * Une pièce d'armure masque les volumes de vêtements du membre qu'elle couvre : le casque la tête, le plastron le buste
 * et les bras, les jambières les jambes et les pans de jupe (pas les chaussures, qu'elles ne couvrent pas), les bottes
 * les chaussures et les chaussettes seulement (le pantalon reste au-dessus d'elles).
 */
public final class ArmorCover {

    private ArmorCover() {
    }

    public static boolean hides(Bone bone, ClothingSlot slot, boolean head, boolean chest, boolean legs, boolean feet) {
        return switch (bone) {
            case HEAD -> head;
            case BODY, RIGHT_ARM, LEFT_ARM -> chest;
            case RIGHT_LEG, LEFT_LEG -> legs && slot != ClothingSlot.SHOES
                    || feet && (slot == ClothingSlot.SHOES || slot == ClothingSlot.SOCKS);
            case SKIRT_FRONT, SKIRT_BACK -> legs && slot != ClothingSlot.SHOES;
        };
    }
}
