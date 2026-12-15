package fr.eriniumgroup.roleplay.client.web;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class WebPagesTest {
    @Test
    void seulesNosPagesPeuventParlerAuJeu() {
        assertTrue(WebPages.isModPage("mod://erinium_roleplay/regions/index.html"));
        assertFalse(WebPages.isModPage("https://exemple.org/"));
        assertFalse(WebPages.isModPage("mod://autre_mod/regions/index.html"));
        assertFalse(WebPages.isModPage("mod://erinium_roleplay.exemple.org/x"));
        assertFalse(WebPages.isModPage("https://exemple.org/mod://erinium_roleplay/x"));
        assertFalse(WebPages.isModPage("mod://erinium_roleplay"));
        assertFalse(WebPages.isModPage(null));
    }
}
