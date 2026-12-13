package fr.eriniumgroup.roleplay.protection.logic;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/** Range les noms qui se recouvriraient à l'écran. */
public final class LabelLayout {

    /** La place d'un nom à l'écran : centre horizontal, bord haut, largeur et hauteur, y vers le bas. */
    public record Box(double x, double top, double width, double height) {
    }

    private LabelLayout() {
    }

    /**
     * De combien de fois sa hauteur chaque nom doit descendre pour ne gêner aucun de ceux qui le précèdent dans la
     * liste (mettre le plus proche en premier, il garde sa place) : il se pose juste sous celui qu'il gêne.
     */
    public static double[] lines(List<Box> boxes) {
        double[] lines = new double[boxes.size()];
        List<Box> placed = new ArrayList<>(boxes.size());
        for (int i = 0; i < boxes.size(); i++) {
            Box box = boxes.get(i);
            Box at = box;
            for (Box other = blocking(at, placed); other != null; other = blocking(at, placed)) {
                at = new Box(box.x(), other.top() + other.height(), box.width(), box.height());
                lines[i] = (at.top() - box.top()) / box.height();
            }
            placed.add(at);
        }
        return lines;
    }

    @Nullable
    private static Box blocking(Box box, List<Box> others) {
        for (Box other : others) {
            if (Math.abs(box.x() - other.x()) < (box.width() + other.width()) / 2
                    && box.top() < other.top() + other.height() && other.top() < box.top() + box.height()) {
                return other;
            }
        }
        return null;
    }
}
