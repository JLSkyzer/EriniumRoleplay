package fr.eriniumgroup.roleplay.character.clothing.look;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Les pièces « ajustées » (bracelet, sac, collier, ceinture de mode) se resserrent contre la coque la plus gonflée portée
 * dessous, au lieu de flotter ({@code resserrer} du pack). Seules leurs positions changent, pas leur texture.
 */
public final class Tighten {

    /** Écart laissé au-dessus de la couche du dessous. */
    private static final double GAP = .07;

    private Tighten() {
    }

    /** @param worn les géométries portées, par rang ; la liste rendue est dans le même ordre */
    public static List<Geometry> apply(List<Geometry> worn) {
        List<Geometry> out = new ArrayList<>(worn.size());
        for (Geometry geometry : worn) {
            Map<Bone, Double> shifts = shifts(worn, geometry);
            if (shifts.isEmpty()) {
                out.add(geometry);
                continue;
            }
            List<Geometry.Cuboid> cuboids = new ArrayList<>(geometry.cuboids().size());
            for (Geometry.Cuboid cuboid : geometry.cuboids()) {
                cuboids.add(cuboid.fit() == null ? cuboid : tightened(cuboid, shifts.get(cuboid.bone())));
            }
            out.add(new Geometry(geometry.atlas(), List.copyOf(cuboids)));
        }
        return out;
    }

    /** De combien les cuboïdes ajustés de cette pièce avancent, par os. */
    private static Map<Bone, Double> shifts(List<Geometry> worn, Geometry geometry) {
        Map<Bone, List<Geometry.Cuboid>> fitted = new EnumMap<>(Bone.class);
        for (Geometry.Cuboid cuboid : geometry.cuboids()) {
            if (cuboid.fit() != null) {
                fitted.computeIfAbsent(cuboid.bone(), bone -> new ArrayList<>()).add(cuboid);
            }
        }
        Map<Bone, Double> shifts = new EnumMap<>(Bone.class);
        fitted.forEach((bone, cuboids) -> {
            double inflate = cuboids.get(0).fit().e();
            double low = Double.MAX_VALUE, high = -Double.MAX_VALUE;
            for (Geometry.Cuboid cuboid : cuboids) {
                low = Math.min(low, cuboid.from()[1]);
                high = Math.max(high, cuboid.to()[1]);
            }
            shifts.put(bone, Math.max(0, inflate - GAP - underneath(worn, geometry, bone, low, high, inflate)));
        });
        return shifts;
    }

    /** Le gonflement de la coque la plus épaisse portée sous la pièce, sur les mêmes hauteurs ; 0 sans coque. */
    private static double underneath(List<Geometry> worn, Geometry self, Bone bone, double low, double high,
                                     double inflate) {
        double deepest = Double.NaN;
        for (Geometry geometry : worn) {
            if (geometry == self) {
                continue;
            }
            for (Geometry.Cuboid c : geometry.cuboids()) {
                double shell = bone.front() - c.from()[2];
                if (c.shell() && c.bone() == bone && c.from()[1] < high && c.to()[1] > low && shell < inflate - .01) {
                    deepest = Double.isNaN(deepest) ? shell : Math.max(deepest, shell);
                }
            }
        }
        return Double.isNaN(deepest) ? 0 : deepest;
    }

    private static Geometry.Cuboid tightened(Geometry.Cuboid c, double shift) {
        double[] from = c.from().clone(), to = c.to().clone(), pivot = c.pivot().clone();
        String toward = c.fit().toward();
        if ("tour".equals(toward)) {
            from[0] += shift;
            from[2] += shift;
            to[0] -= shift;
            to[2] -= shift;
            if (to[1] > c.bone().top()) {
                to[1] -= shift;
            }
        } else {
            int axis;
            int sign;
            switch (toward) {
                case "north" -> {
                    axis = 2;
                    sign = 1;
                }
                case "south" -> {
                    axis = 2;
                    sign = -1;
                }
                case "east" -> {
                    axis = 0;
                    sign = -1;
                }
                case "west" -> {
                    axis = 0;
                    sign = 1;
                }
                case "up" -> {
                    axis = 1;
                    sign = -1;
                }
                default -> throw new IllegalStateException("sens de resserrage inconnu : " + toward);
            }
            for (double[] point : new double[][]{from, to, pivot}) {
                point[axis] += sign * shift;
            }
        }
        return new Geometry.Cuboid(c.bone(), from, to, c.rotation(), pivot, c.uv(), c.shell(), c.fit());
    }
}
