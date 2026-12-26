package fr.eriniumgroup.roleplay.dev;

/** Les bancs ne s'activent que sur une propriété de lancement : un runClient ordinaire n'est jamais touché. */
public final class ProbeConfig {
    /** Valeur de {@code -Derinium.probe} pour le banc de cadence des pages MCEF. */
    public static final String MCEF_FPS = "mcef-fps";

    /** Valeur de {@code -Derinium.probe} pour les captures de l'affichage des régions. */
    public static final String REGIONS = "regions";

    /** Valeur de {@code -Derinium.probe} pour la preuve du pont entre une page et le jeu. */
    public static final String PAGE = "page";

    /** Valeur de {@code -Derinium.probe} pour le parcours de connexion par mot de passe, avec un vrai client. */
    public static final String AUTH = "auth";

    /** Valeur de {@code -Derinium.probe} pour les textes du jeu joués en français puis en anglais. */
    public static final String LANGUAGES = "langues";

    /** Valeur de {@code -Derinium.probe} pour la création de personnage, avec un vrai client. */
    public static final String CHARACTER = "personnage";

    /** Valeur de {@code -Derinium.probe} pour les vêtements à l'écran. */
    public static final String CLOTHING = "clothing";

    /** Valeur de {@code -Derinium.probe} pour la vidéo des vêtements. */
    public static final String FILM = "film-tenues";

    /** Valeurs de {@code -Derinium.probe} pour l'essai à deux joueurs : chaque client, puis son serveur dédié. */
    public static final String DUO = "duo";
    public static final String DUO_SERVER = "duo-serveur";

    /** Valeurs de {@code -Derinium.probe} pour la reconnexion par adresse : le client, puis son serveur dédié. */
    public static final String RETOUR = "retour";
    public static final String RETOUR_SERVER = "retour-serveur";

    private ProbeConfig() {
    }

    public static boolean actif() {
        return MCEF_FPS.equals(System.getProperty("erinium.probe"));
    }

    public static boolean regions() {
        return REGIONS.equals(System.getProperty("erinium.probe"));
    }

    public static boolean page() {
        return PAGE.equals(System.getProperty("erinium.probe"));
    }

    public static boolean auth() {
        return AUTH.equals(System.getProperty("erinium.probe"));
    }

    public static boolean languages() {
        return LANGUAGES.equals(System.getProperty("erinium.probe"));
    }

    public static boolean character() {
        return CHARACTER.equals(System.getProperty("erinium.probe"));
    }

    public static boolean clothing() {
        return CLOTHING.equals(System.getProperty("erinium.probe"));
    }

    public static boolean film() {
        return FILM.equals(System.getProperty("erinium.probe"));
    }

    public static boolean duo() {
        return DUO.equals(System.getProperty("erinium.probe"));
    }

    public static boolean duoServer() {
        return DUO_SERVER.equals(System.getProperty("erinium.probe"));
    }

    public static boolean retour() {
        return RETOUR.equals(System.getProperty("erinium.probe"));
    }

    public static boolean retourServer() {
        return RETOUR_SERVER.equals(System.getProperty("erinium.probe"));
    }

    /** Un banc est en cours : sa fenêtre ne doit prendre ni le focus ni l'écran principal. */
    public static boolean discret() {
        return actif() || regions() || page() || auth() || languages() || character() || clothing() || film() || duo()
                || retour();
    }
}
