package fr.eriniumgroup.roleplay.client.web.mcef;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class MCEFDownloaderUrlTest {

    @Test
    void lesNativesSontSousLeCommitDuForkSansDossierIntermediaire() {
        MCEFPlatform p = MCEFPlatform.getPlatform();
        MCEFDownloader d = new MCEFDownloader("https://h", "abc123", p);
        assertEquals("https://h/abc123/" + p.getNormalizedName() + ".tar.gz", d.getJavaCefDownloadUrl());
        assertEquals("https://h/abc123/" + p.getNormalizedName() + ".tar.gz.sha256", d.getJavaCefChecksumDownloadUrl());
    }
}
