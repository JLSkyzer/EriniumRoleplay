package fr.eriniumgroup.roleplay.client.web.mcef;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class MCEFDownloaderCommitTest {

    @Test
    void unCommitAbsentEstUneErreurClaire() {
        // Avant : NullPointerException dans formatURL, qui tuait le fil de telechargement sans le declarer en echec.
        MCEFPlatform p = MCEFPlatform.getPlatform();
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> new MCEFDownloader("https://h", null, p));
        assertEquals("commit java-cef inconnu", e.getMessage());
    }

    @Test
    void unMiroirAbsentEstUneErreurClaire() {
        MCEFPlatform p = MCEFPlatform.getPlatform();
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> new MCEFDownloader(null, "abc", p));
        assertEquals("miroir de telechargement inconnu", e.getMessage());
    }
}
