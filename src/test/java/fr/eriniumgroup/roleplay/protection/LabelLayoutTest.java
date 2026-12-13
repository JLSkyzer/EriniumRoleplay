package fr.eriniumgroup.roleplay.protection;

import fr.eriniumgroup.roleplay.protection.logic.LabelLayout;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

class LabelLayoutTest {

    @Test
    void namesApartStayWhereTheyAre() {
        assertArrayEquals(new double[]{0, 0}, LabelLayout.lines(List.of(box(0, 0), box(200, 0))), 1e-9);
    }

    @Test
    void anOverlappingNameDropsJustUnderTheNearerOne() {
        assertArrayEquals(new double[]{0, 0.6}, LabelLayout.lines(List.of(box(0, 0), box(30, 4))), 1e-9);
    }

    @Test
    void namesAtTheSamePlaceStackInOrder() {
        assertArrayEquals(new double[]{0, 1, 2}, LabelLayout.lines(List.of(box(0, 0), box(0, 0), box(0, 0))), 1e-9);
    }

    @Test
    void aDroppedNameSkipsEveryTakenPlace() {
        // Le troisième gêne le premier, puis, descendu sous lui, le deuxième.
        assertArrayEquals(new double[]{0, 0, 2.2}, LabelLayout.lines(List.of(box(0, 0), box(0, 12), box(0, 0))), 1e-9);
    }

    /** Un nom large de 100 et haut de 10, centré en x, son bord haut en top. */
    private static LabelLayout.Box box(double x, double top) {
        return new LabelLayout.Box(x, top, 100, 10);
    }
}
