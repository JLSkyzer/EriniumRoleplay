package fr.eriniumgroup.roleplay.dev;

/**
 * Le fil de l'essai à deux joueurs ({@link DuoClientFlow} et {@link DuoServerFlow}) : les phrases que le serveur annonce à
 * tous et celles que les joueurs disent au chat. Elles servent de signaux entre les trois jeux et racontent le film.
 */
final class DuoScript {

    static final String ALICE = "Alice";
    static final String BRUNO = "Bruno";
    /** En boucle locale seulement : le serveur d'essai n'est pas joignable depuis le réseau. */
    static final String ADDRESS = "127.0.0.1:25599";
    /** Mot de passe d'essai des deux comptes, sur le serveur jetable de l'essai. */
    static final String PASSWORD = "Duo-essai-2026";

    // Annonces du serveur.
    static final String FACE = "Les deux personnages sont créés : les voici face à face.";
    static final String BRUNO_SHOWS = "Au tour de Bruno de montrer sa carte.";
    static final String NO_RIGHT = "Alice essaie de retoucher Bruno (/adminskin) sans avoir de rang.";
    static final String CHECKED = "Alice n'a pas le droit : rien ne s'est ouvert chez Bruno.";
    static final String RANKED = "Alice reçoit le rang « staff » (erinium_rank_renewed).";
    static final String CHANGED = "La retouche de Bruno est enregistrée.";
    static final String UNRANKED = "Le rang « staff » est retiré à Alice.";
    static final String RECONNECT = "Bruno se déconnecte puis revient.";
    static final String END = "Essai terminé.";

    // Ce que les joueurs disent au chat.
    static final String THANKS_ALICE = "Merci Alice !";
    static final String THANKS_BRUNO = "Merci Bruno !";
    static final String NOTHING = "Rien ne se passe.";
    static final String NEW_LOOK = "Voilà ma nouvelle tête.";
    static final String NICE = "Très réussi.";
    static final String NOTED = "C'est noté.";
    static final String BACK = "Me revoilà.";

    private DuoScript() {
    }
}
