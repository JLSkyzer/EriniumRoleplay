package fr.eriniumgroup.roleplay.protection;

import com.sk89q.worldedit.math.BlockVector2;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldguard.protection.regions.GlobalProtectedRegion;
import com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion;
import com.sk89q.worldguard.protection.regions.ProtectedPolygonalRegion;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import fr.eriniumgroup.roleplay.protection.logic.RegionShape;
import fr.eriniumgroup.roleplay.protection.logic.RegionViewRules;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les régions montrées à un joueur : droits, portée, nombre, et forme transmise. */
class RegionViewRulesTest {

    /** Cuboïde d'une case de large, posé à {@code x} sur l'axe z = 0. */
    private static ProtectedRegion at(String id, int x) {
        return new ProtectedCuboidRegion(id, BlockVector3.at(x, 60, 0), BlockVector3.at(x, 70, 0));
    }

    private static List<String> ids(List<RegionShape> shapes) {
        return shapes.stream().map(RegionShape::id).toList();
    }

    @Test
    void selectsOnlyVisibleRegionsInRange() {
        List<ProtectedRegion> regions = List.of(at("proche", 100), at("loin", 200), at("cachee", 10),
                new GlobalProtectedRegion("__global__"));

        List<RegionShape> shown = RegionViewRules.select(regions, region -> !region.getId().equals("cachee"), 0, 0);

        assertEquals(List.of("proche"), ids(shown));
    }

    @Test
    void keepsTheHundredNearestSortedById() {
        List<ProtectedRegion> regions = new ArrayList<>();
        for (int i = 119; i >= 0; i--) {
            regions.add(at(String.format(Locale.ROOT, "r%03d", i), i));
        }

        List<RegionShape> shown = RegionViewRules.select(regions, region -> true, 0, 0);

        assertEquals(100, shown.size());
        assertEquals("r000", shown.get(0).id());
        assertEquals("r099", shown.get(99).id());
    }

    @Test
    void hugePolygonBecomesItsBox() {
        List<BlockVector2> points = new ArrayList<>();
        for (int i = 0; i < 300; i++) {
            points.add(BlockVector2.at(i % 30, i / 30));
        }
        ProtectedRegion polygon = new ProtectedPolygonalRegion("contour", points, 60, 70);

        RegionShape shape = RegionShape.of(polygon);

        assertEquals(RegionShape.Kind.CUBOID, shape.kind());
        assertEquals(List.of(new RegionShape.Column(0, 0), new RegionShape.Column(29, 9)), shape.points());
        assertEquals(60, shape.minY());
        assertEquals(70, shape.maxY());
    }

    @Test
    void regionsAroundThePlayerComeHighestPriorityFirst() {
        ProtectedRegion city = new ProtectedCuboidRegion("ville", BlockVector3.at(0, 0, 0), BlockVector3.at(50, 100, 50));
        ProtectedRegion office = new ProtectedCuboidRegion("bureau", BlockVector3.at(0, 60, 0), BlockVector3.at(5, 70, 5));
        office.setPriority(20);
        List<RegionShape> shapes = List.of(RegionShape.of(city), RegionShape.of(at("ailleurs", 40)), RegionShape.of(office));

        assertEquals(List.of("bureau", "ville"), ids(RegionViewRules.around(shapes, 2.5, 65, 2.5)));
    }

    @Test
    void containsFollowsThePolygon() {
        // Un L : le carré x 6..10, z 6..10 manque.
        List<BlockVector2> points = List.of(BlockVector2.at(0, 0), BlockVector2.at(10, 0), BlockVector2.at(10, 5),
                BlockVector2.at(5, 5), BlockVector2.at(5, 10), BlockVector2.at(0, 10));
        RegionShape shape = RegionShape.of(new ProtectedPolygonalRegion("angle", points, 60, 70));

        assertTrue(shape.contains(2.5, 65, 8.5));
        assertFalse(shape.contains(8.5, 65, 8.5), "le creux du L n'est pas dans la region");
        assertFalse(shape.contains(2.5, 72, 2.5), "au-dessus de la region");
    }
}
