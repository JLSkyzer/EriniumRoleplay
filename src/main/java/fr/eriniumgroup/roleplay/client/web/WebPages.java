package fr.eriniumgroup.roleplay.client.web;

import fr.eriniumgroup.roleplay.core.Reference;

/** Quelles pages ont le droit de parler au jeu : seulement celles embarquées dans le mod (schéma {@code mod://}). */
public final class WebPages {
    private static final String PREFIX = "mod://" + Reference.MOD_ID + "/";

    private WebPages() {
    }

    public static boolean isModPage(String url) {
        return url != null && url.startsWith(PREFIX);
    }
}
