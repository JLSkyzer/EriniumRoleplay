package fr.eriniumgroup.roleplay.client.web.mcef;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class GuiFrameRateTest {

    @Test
    void trenteEtSoixanteSontReconnus() {
        assertEquals(GuiFrameRate.FPS_30, GuiFrameRate.parse("30"));
        assertEquals(GuiFrameRate.FPS_60, GuiFrameRate.parse("60"));
    }

    @Test
    void lesEspacesAutourSontIgnores() {
        assertEquals(GuiFrameRate.FPS_30, GuiFrameRate.parse(" 30 "));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"abc", "0", "-5", "45", "120", "30.5", "60fps"})
    void toutAutreContenuDonneLeDefaut(String brut) {
        assertEquals(GuiFrameRate.DEFAULT, GuiFrameRate.parse(brut));
    }

    @Test
    void leDefautEstSoixanteEtChaqueValeurDonneSaCadence() {
        assertEquals(60, GuiFrameRate.DEFAULT.fps());
        assertEquals(30, GuiFrameRate.FPS_30.fps());
        assertEquals(60, GuiFrameRate.FPS_60.fps());
    }
}
