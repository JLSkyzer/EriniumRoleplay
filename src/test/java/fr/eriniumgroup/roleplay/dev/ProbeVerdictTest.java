package fr.eriniumgroup.roleplay.dev;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class ProbeVerdictTest {

    @Test
    void medianeDUnNombreImpairDeValeurs() {
        assertEquals(30.0, ProbeVerdict.median(List.of(31.0, 5.0, 30.0)), 0.0);
    }

    @Test
    void medianeDUnNombrePairEstLaMoyenneDesDeuxCentrales() {
        assertEquals(45.0, ProbeVerdict.median(List.of(30.0, 60.0, 1.0, 100.0)), 0.0);
    }

    @Test
    void medianeIgnoreUnPicIsole() {
        assertEquals(60.0, ProbeVerdict.median(List.of(60.0, 60.0, 240.0, 59.0, 61.0)), 0.0);
    }

    @Test
    void medianeSansValeurEstUneErreur() {
        assertThrows(IllegalArgumentException.class, () -> ProbeVerdict.median(List.of()));
    }

    @Test
    void okDansLaFourchetteNeufDixiemesAOnzeDixiemes() {
        assertTrue(ProbeVerdict.ok(54.0, 60));
        assertTrue(ProbeVerdict.ok(66.0, 60));
        assertFalse(ProbeVerdict.ok(53.9, 60));
        assertFalse(ProbeVerdict.ok(66.1, 60));
        assertFalse(ProbeVerdict.ok(30.0, 60));
    }

    @Test
    void limiteParLeJeuQuandSesImagesNeDepassentPasOnzeDixiemesDeLaCible() {
        assertTrue(ProbeVerdict.limitedByGame(59.0, 60));
        assertTrue(ProbeVerdict.limitedByGame(66.0, 60));
        assertFalse(ProbeVerdict.limitedByGame(66.1, 60));
        assertFalse(ProbeVerdict.limitedByGame(300.0, 60));
    }
}
