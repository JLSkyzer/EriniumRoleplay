package fr.eriniumgroup.roleplay.client.web.mcef;

/**
 * Cadence maximale des pages web des GUI, choisie par le joueur.
 * CEF 116 plafonne le rendu hors écran à 60 images par seconde (30 par défaut).
 */
public enum GuiFrameRate {
    FPS_30(30),
    FPS_60(60);

    /** Valeur prise quand le réglage est absent ou illisible. */
    public static final GuiFrameRate DEFAULT = FPS_60;

    private final int fps;

    GuiFrameRate(int fps) {
        this.fps = fps;
    }

    public int fps() {
        return fps;
    }

    /** @return la cadence désignée par {@code raw}, ou {@link #DEFAULT} si le texte est absent, illisible ou hors choix. */
    public static GuiFrameRate parse(String raw) {
        if (raw == null) return DEFAULT;
        String texte = raw.trim();
        for (GuiFrameRate valeur : values()) {
            if (Integer.toString(valeur.fps).equals(texte)) return valeur;
        }
        return DEFAULT;
    }
}
