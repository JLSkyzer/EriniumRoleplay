package fr.eriniumgroup.roleplay.protection.logic;

import com.sk89q.worldedit.math.BlockVector2;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import com.sk89q.worldguard.protection.regions.RegionType;

import javax.annotation.Nullable;
import java.util.List;

/**
 * La forme d'une région, telle qu'on la transmet et qu'on la dessine. Pour un cuboïde, {@code points} porte ses deux
 * coins (minimum puis maximum) ; pour un polygone, ses sommets.
 */
public record RegionShape(String id, int priority, Kind kind, int minY, int maxY, List<Column> points) {

    public enum Kind { CUBOID, POLYGON }

    public record Column(int x, int z) {
    }

    /** {@code null} pour {@code __global__}, qui n'a pas de forme. */
    @Nullable
    public static RegionShape of(ProtectedRegion region) {
        if (region.getType() == RegionType.GLOBAL) {
            return null;
        }
        BlockVector3 min = region.getMinimumPoint();
        BlockVector3 max = region.getMaximumPoint();
        Kind kind = Kind.CUBOID;
        List<Column> points = List.of(new Column(min.getBlockX(), min.getBlockZ()),
                new Column(max.getBlockX(), max.getBlockZ()));
        // Au-delà, le polygone est montré comme le rectangle qui l'entoure : la liste doit tenir dans un paquet.
        if (region.getType() == RegionType.POLYGON) {
            List<BlockVector2> vertices = region.getPoints();
            if (vertices.size() <= RegionViewRules.MAX_POINTS) {
                kind = Kind.POLYGON;
                points = vertices.stream().map(v -> new Column(v.getBlockX(), v.getBlockZ())).toList();
            }
        }
        return new RegionShape(region.getId(), region.getPriority(), kind, min.getBlockY(), max.getBlockY(), points);
    }

    /**
     * Le contour à dessiner sur un plan : les quatre coins d'un pavé, à l'extérieur de ses blocs ; les sommets d'un
     * polygone.
     */
    public List<Column> footprint() {
        if (kind == Kind.POLYGON) {
            return points;
        }
        Column min = points.get(0);
        Column max = points.get(1);
        return List.of(min, new Column(max.x() + 1, min.z()), new Column(max.x() + 1, max.z() + 1),
                new Column(min.x(), max.z() + 1));
    }

    /** Vrai pour un point du monde dans la région ; les blocs du bord en font partie. */
    public boolean contains(double x, double y, double z) {
        if (y < minY || y >= maxY + 1) {
            return false;
        }
        if (kind == Kind.CUBOID) {
            return x >= points.get(0).x() && x < points.get(1).x() + 1
                    && z >= points.get(0).z() && z < points.get(1).z() + 1;
        }
        boolean inside = false;
        for (int i = 0; i < points.size(); i++) {
            double ax = points.get(i).x() + 0.5;
            double az = points.get(i).z() + 0.5;
            Column next = points.get((i + 1) % points.size());
            double bx = next.x() + 0.5;
            double bz = next.z() + 0.5;
            double t = RegionOutline.projection(x, z, ax, az, bx, bz);
            if (Math.hypot(x - ax - t * (bx - ax), z - az - t * (bz - az)) <= 0.5) {
                return true;
            }
            if ((az > z) != (bz > z) && x < ax + (z - az) * (bx - ax) / (bz - az)) {
                inside = !inside;
            }
        }
        return inside;
    }
}
