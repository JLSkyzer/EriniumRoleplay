package fr.eriniumgroup.roleplay.dev;

import java.util.ArrayList;
import java.util.List;

/** Regles pures du banc de cadence : mediane des releves, fourchette acceptee, jeu trop lent pour conclure. */
public final class ProbeVerdict {
    private ProbeVerdict() {
    }

    public static double median(List<Double> values) {
        if (values.isEmpty()) {
            throw new IllegalArgumentException("aucune valeur");
        }
        List<Double> tri = new ArrayList<>(values);
        tri.sort(null);
        int n = tri.size();
        return n % 2 == 1 ? tri.get(n / 2) : (tri.get(n / 2 - 1) + tri.get(n / 2)) / 2.0;
    }

    /** La mesure est dans [0,9 x cible ; 1,1 x cible]. */
    public static boolean ok(double measured, int target) {
        return measured >= 0.9 * target && measured <= 1.1 * target;
    }

    /** Le jeu ne tourne pas assez vite pour que la page puisse atteindre la cible : on ne conclut pas. */
    public static boolean limitedByGame(double gameFps, int target) {
        return gameFps <= 1.1 * target;
    }
}
