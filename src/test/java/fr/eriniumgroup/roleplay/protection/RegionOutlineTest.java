package fr.eriniumgroup.roleplay.protection;

import fr.eriniumgroup.roleplay.protection.logic.RegionOutline;
import fr.eriniumgroup.roleplay.protection.logic.RegionShape;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.DoubleStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les traits et les étiquettes d'une région, en coordonnées du monde. */
class RegionOutlineTest {

    private static RegionShape cuboid(String id, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        return new RegionShape(id, 0, RegionShape.Kind.CUBOID, minY, maxY,
                List.of(new RegionShape.Column(minX, minZ), new RegionShape.Column(maxX, maxZ)));
    }

    @Test
    void cuboidEdgesReachTheOuterFace() {
        List<RegionOutline.Segment> edges = RegionOutline.segments(cuboid("bloc", 0, 0, 0, 0, 0, 0), 500);

        assertEquals(12, edges.size());
        assertTrue(edges.stream()
                .flatMapToDouble(s -> DoubleStream.of(s.x1(), s.y1(), s.z1(), s.x2(), s.y2(), s.z2()))
                .allMatch(c -> c == 0.0 || c == 1.0), "les bords sont a min et max + 1");
    }

    @Test
    void beltFollowsTheViewerInsideTheHeight() {
        RegionShape city = cuboid("ville", 0, -64, 0, 100, 319, 100);

        List<RegionOutline.Segment> inside = RegionOutline.segments(city, 70);

        assertEquals(16, inside.size());
        assertEquals(4, inside.stream().filter(s -> s.y1() == 70 && s.y2() == 70).count());
        assertEquals(12, RegionOutline.segments(city, 400).size());
    }

    @Test
    void labelSitsOnTheNearestWall() {
        List<RegionShape> shapes = List.of(cuboid("maison", 0, 60, 0, 9, 70, 9));

        assertEquals(new RegionOutline.Label(10, 65, 5, 0), RegionOutline.labels(shapes, 20, 65, 5).get(0));
        assertEquals(new RegionOutline.Label(0, 65, 5, 0), RegionOutline.labels(shapes, 2, 65, 5).get(0));
        assertEquals(71, RegionOutline.labels(shapes, 20, 100, 5).get(0).y());
        assertEquals(60, RegionOutline.labels(shapes, 20, 0, 5).get(0).y());
    }

    @Test
    void identicalRegionsStackTheirLabels() {
        List<RegionShape> shapes = List.of(cuboid("a", 0, 60, 0, 9, 70, 9), cuboid("b", 0, 60, 0, 9, 70, 9));

        List<RegionOutline.Label> labels = RegionOutline.labels(shapes, 20, 65, 5);

        // L'écart se compte en lignes de texte : le texte grandit avec la distance, un écart en blocs ne suffirait pas.
        assertEquals(new RegionOutline.Label(10, 65, 5, 0), labels.get(0));
        assertEquals(new RegionOutline.Label(10, 65, 5, 1), labels.get(1));
    }
}
