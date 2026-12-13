package fr.eriniumgroup.roleplay.protection.logic;

import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;

/** Quelles régions montrer à un joueur placé en ({@code x}, {@code z}). */
public final class RegionViewRules {

    public static final int RANGE = 128;
    public static final int LIMIT = 100;
    public static final int MAX_POINTS = 256;

    private RegionViewRules() {
    }

    /**
     * Les régions visibles à moins de {@link #RANGE} blocs, les {@link #LIMIT} plus proches, rangées par identifiant :
     * la liste ne change pas parce que le joueur marche.
     */
    public static List<RegionShape> select(Collection<ProtectedRegion> regions, Predicate<ProtectedRegion> visible,
                                           double x, double z) {
        return regions.stream()
                .filter(region -> distance(region, x, z) <= RANGE && visible.test(region))
                .sorted(Comparator.<ProtectedRegion>comparingDouble(region -> distance(region, x, z))
                        .thenComparing(ProtectedRegion::getId))
                .map(RegionShape::of)
                .filter(Objects::nonNull)
                .limit(LIMIT)
                .sorted(Comparator.comparing(RegionShape::id))
                .toList();
    }

    /** Les régions où se trouve ce point, la plus prioritaire d'abord. */
    public static List<RegionShape> around(List<RegionShape> shapes, double x, double y, double z) {
        return shapes.stream()
                .filter(shape -> shape.contains(x, y, z))
                .sorted(Comparator.comparingInt(RegionShape::priority).reversed().thenComparing(RegionShape::id))
                .toList();
    }

    /** Distance horizontale à la boîte qui entoure la région, nulle quand on est dedans. */
    private static double distance(ProtectedRegion region, double x, double z) {
        BlockVector3 min = region.getMinimumPoint();
        BlockVector3 max = region.getMaximumPoint();
        double dx = Math.max(0, Math.max(min.getBlockX() - x, x - max.getBlockX() - 1));
        double dz = Math.max(0, Math.max(min.getBlockZ() - z, z - max.getBlockZ() - 1));
        return Math.hypot(dx, dz);
    }
}
