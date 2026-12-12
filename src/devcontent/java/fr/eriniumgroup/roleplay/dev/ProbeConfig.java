package fr.eriniumgroup.roleplay.dev;

/** Le banc de cadence ne s'active que sur une propriété de lancement : un runClient ordinaire n'est jamais touché. */
public final class ProbeConfig {
    /** Valeur de {@code -Derinium.probe} pour le banc de cadence des pages MCEF. */
    public static final String MCEF_FPS = "mcef-fps";

    private ProbeConfig() {
    }

    public static boolean actif() {
        return MCEF_FPS.equals(System.getProperty("erinium.probe"));
    }
}
