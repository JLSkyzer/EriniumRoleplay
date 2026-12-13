package fr.eriniumgroup.roleplay.protection.logic;

import java.util.ArrayList;
import java.util.List;

/** Les traits et les étiquettes d'une région, en coordonnées du monde. */
public final class RegionOutline {

    private static final double LABEL_STEP = 0.35;

    public record Segment(double x1, double y1, double z1, double x2, double y2, double z2) {
    }

    public record Point(double x, double y, double z) {
    }

    private record Corner(double x, double z) {
    }

    private RegionOutline() {
    }

    /**
     * Les contours bas et haut, les arêtes verticales, et un contour à la hauteur de l'observateur quand elle tombe
     * entre les deux : sans lui, une région qui va du fond du monde au ciel ne montre que des piliers.
     */
    public static List<Segment> segments(RegionShape shape, double viewerY) {
        double bottom = shape.minY();
        double top = shape.maxY() + 1;
        List<Corner> corners = corners(shape);
        List<Segment> segments = new ArrayList<>();
        for (int i = 0; i < corners.size(); i++) {
            Corner a = corners.get(i);
            Corner b = corners.get((i + 1) % corners.size());
            segments.add(new Segment(a.x(), bottom, a.z(), b.x(), bottom, b.z()));
            segments.add(new Segment(a.x(), top, a.z(), b.x(), top, b.z()));
            segments.add(new Segment(a.x(), bottom, a.z(), a.x(), top, a.z()));
            if (viewerY > bottom && viewerY < top) {
                segments.add(new Segment(a.x(), viewerY, a.z(), b.x(), viewerY, b.z()));
            }
        }
        return segments;
    }

    /**
     * Une étiquette par région, dans le même ordre : sur la paroi la plus proche, à hauteur des yeux. Celles qui
     * tomberaient au même endroit s'empilent.
     */
    public static List<Point> labels(List<RegionShape> shapes, double x, double eyeY, double z) {
        List<Point> labels = new ArrayList<>();
        for (RegionShape shape : shapes) {
            Corner wall = nearest(corners(shape), x, z);
            double y = Math.max(shape.minY(), Math.min(eyeY, shape.maxY() + 1));
            while (taken(labels, wall, y)) {
                y += LABEL_STEP;
            }
            labels.add(new Point(wall.x(), y, wall.z()));
        }
        return labels;
    }

    /** Où tombe (x, z) le long du côté a-b : 0 en a, 1 en b. */
    static double projection(double x, double z, double ax, double az, double bx, double bz) {
        double length = (bx - ax) * (bx - ax) + (bz - az) * (bz - az);
        return length == 0 ? 0
                : Math.max(0, Math.min(1, ((x - ax) * (bx - ax) + (z - az) * (bz - az)) / length));
    }

    private static boolean taken(List<Point> labels, Corner wall, double y) {
        return labels.stream().anyMatch(other -> Math.abs(other.x() - wall.x()) < 1
                && Math.abs(other.z() - wall.z()) < 1 && Math.abs(other.y() - y) < 0.3);
    }

    private static Corner nearest(List<Corner> corners, double x, double z) {
        Corner best = corners.get(0);
        for (int i = 0; i < corners.size(); i++) {
            Corner a = corners.get(i);
            Corner b = corners.get((i + 1) % corners.size());
            double t = projection(x, z, a.x(), a.z(), b.x(), b.z());
            Corner point = new Corner(a.x() + t * (b.x() - a.x()), a.z() + t * (b.z() - a.z()));
            if (Math.hypot(point.x() - x, point.z() - z) < Math.hypot(best.x() - x, best.z() - z)) {
                best = point;
            }
        }
        return best;
    }

    /** Un cuboïde passe par la face extérieure de ses blocs ; un polygone par le centre de ses sommets. */
    private static List<Corner> corners(RegionShape shape) {
        if (shape.kind() == RegionShape.Kind.POLYGON) {
            return shape.points().stream().map(p -> new Corner(p.x() + 0.5, p.z() + 0.5)).toList();
        }
        double minX = shape.points().get(0).x();
        double minZ = shape.points().get(0).z();
        double maxX = shape.points().get(1).x() + 1;
        double maxZ = shape.points().get(1).z() + 1;
        return List.of(new Corner(minX, minZ), new Corner(maxX, minZ), new Corner(maxX, maxZ), new Corner(minX, maxZ));
    }
}
