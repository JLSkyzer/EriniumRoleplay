package fr.eriniumgroup.roleplay.character.clothing.logic;

import fr.eriniumgroup.roleplay.character.clothing.ClothingCatalog.Piece;
import fr.eriniumgroup.roleplay.character.clothing.ClothingSlot;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Ce qui se porte avec quoi, et ce qui se voit. Logique pure. */
public final class WearRules {

    public enum Reason {
        WRONG_SLOT,
        WRONG_SEX,
        OCCUPIED,
        INCOMPATIBLE,
        CONFLICT
    }

    /** Un refus et, quand une pièce déjà portée en est la cause, cette pièce. */
    public record Refusal(Reason reason, @Nullable Piece blocker) {

        public String key() {
            return "clothing.refusal." + reason.name().toLowerCase(Locale.ROOT);
        }
    }

    private WearRules() {
    }

    /**
     * Pourquoi {@code piece} ne peut pas aller dans l'emplacement {@code into}, vide si rien ne s'y oppose. La pièce déjà
     * dans {@code into} ne compte pas : l'échanger est un geste du joueur. Rien n'est jamais déplacé tout seul.
     *
     * @param worn les pièces portées, chacune à son emplacement
     * @param sex  le sexe du personnage ({@code m} ou {@code f}), {@code null} sans personnage : pas de restriction
     */
    public static Optional<Refusal> canWear(Map<ClothingSlot, Piece> worn, Piece piece, ClothingSlot into,
                                            @Nullable String sex) {
        if (piece.slot() != into) {
            return refused(Reason.WRONG_SLOT, null);
        }
        if (sex != null && !piece.sexes().contains(sex)) {
            return refused(Reason.WRONG_SEX, null);
        }
        Set<ClothingSlot> taken = covered(piece);
        for (Map.Entry<ClothingSlot, Piece> entry : worn.entrySet()) {
            Piece other = entry.getValue();
            if (entry.getKey() == into) {
                continue;
            }
            Set<ClothingSlot> held = covered(other);
            if (!Collections.disjoint(taken, held)) {
                return refused(Reason.OCCUPIED, other);
            }
            if (!Collections.disjoint(piece.incompatible(), held) || !Collections.disjoint(other.incompatible(), taken)) {
                return refused(Reason.INCOMPATIBLE, other);
            }
            if (piece.conflicts().contains(other.id()) || other.conflicts().contains(piece.id())) {
                return refused(Reason.CONFLICT, other);
            }
        }
        return Optional.empty();
    }

    /** Les emplacements portés dont la pièce n'est plus dessinée (règle {@code cachee} du pack). */
    public static Set<ClothingSlot> hidden(Map<ClothingSlot, Piece> worn) {
        Set<ClothingSlot> hidden = EnumSet.noneOf(ClothingSlot.class);
        worn.forEach((slot, piece) -> {
            for (Piece other : worn.values()) {
                // Une ceinture de mode se porte sur le haut ou la robe : le haut ne la cache pas.
                if (other != piece && other.hides().contains(slot) && !(piece.over() && other.slot() == ClothingSlot.TOP)) {
                    hidden.add(slot);
                }
            }
        });
        return hidden;
    }

    /** Les pièces à dessiner, par rang croissant sur la peau. */
    public static List<Piece> drawn(Map<ClothingSlot, Piece> worn) {
        Set<ClothingSlot> hidden = hidden(worn);
        return worn.entrySet().stream()
                .filter(entry -> !hidden.contains(entry.getKey()))
                .map(Map.Entry::getValue)
                .sorted(Comparator.comparingInt(piece -> piece.slot().rank()))
                .toList();
    }

    private static Set<ClothingSlot> covered(Piece piece) {
        Set<ClothingSlot> covered = EnumSet.of(piece.slot());
        covered.addAll(piece.occupies());
        return covered;
    }

    private static Optional<Refusal> refused(Reason reason, @Nullable Piece blocker) {
        return Optional.of(new Refusal(reason, blocker));
    }
}
