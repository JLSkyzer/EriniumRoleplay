package fr.eriniumgroup.roleplay.character.clothing.look;

import fr.eriniumgroup.roleplay.character.clothing.ClothingCatalog;
import fr.eriniumgroup.roleplay.character.clothing.ClothingSlot;

import java.util.List;
import java.util.Optional;

/**
 * La loi des jupes du pack ({@code loi_jupe} puis {@code pose}) : les pans avant et arrière ne tournent que de ce qui
 * dépasse leur évasement (ils s'appuient sur la jambe sans s'ouvrir en parapluie), 40 degrés au plus, l'arrière à
 * l'opposé de l'avant ; une jupe longue raccourcit le pas des jambes, jusqu'à moitié. Les pièces ont été dessinées et
 * contrôlées avec cette loi : avec une autre, les jambes perceraient.
 *
 * @param flare  évasement, en degrés, du pan avant le plus long
 * @param bottom bas de la jupe la plus longue hors manteau, en pixels du modèle (12 : aucune)
 */
public record SkirtLaw(double flare, double bottom) {

    private static final double HIP = 12;
    private static final double MAX_ANGLE = 40;

    public static Optional<SkirtLaw> of(List<ClothingCatalog.Piece> drawn) {
        ClothingCatalog.Skirt longest = null;
        double bottom = HIP;
        boolean other = false;
        for (ClothingCatalog.Piece piece : drawn) {
            ClothingCatalog.Skirt skirt = piece.skirt();
            if (skirt == null) {
                continue;
            }
            if (longest == null || skirt.bottom() < longest.bottom()
                    || skirt.bottom() == longest.bottom() && skirt.flare() < longest.flare()) {
                longest = skirt;
            }
            // Le pas n'est pas raccourci par un pan de manteau.
            if (piece.slot() != ClothingSlot.JACKET) {
                bottom = other ? Math.min(bottom, skirt.bottom()) : skirt.bottom();
                other = true;
            }
        }
        return longest == null ? Optional.empty()
                : Optional.of(new SkirtLaw(Math.max(0, longest.flare()), bottom));
    }

    /** La part de l'angle des jambes que le pas garde, de 1 à 0,5. */
    public double stride() {
        double t = Math.max(0, Math.min(1, ((HIP - bottom) / HIP - .55) / .35));
        return 1 - .5 * t * t * (3 - 2 * t);
    }

    /**
     * L'angle du pan avant, en degrés vers l'avant ; le pan arrière prend l'opposé.
     *
     * @param rightLeg angle de la jambe droite, en degrés vers l'avant, pas déjà raccourci
     */
    public double panel(double rightLeg, double leftLeg) {
        double forward = Math.max(Math.max(rightLeg, leftLeg), 0);
        return Math.min(forward - Math.min(.8 * flare, forward), MAX_ANGLE);
    }
}
