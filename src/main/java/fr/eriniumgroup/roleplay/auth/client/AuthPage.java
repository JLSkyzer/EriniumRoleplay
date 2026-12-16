package fr.eriniumgroup.roleplay.auth.client;

import fr.eriniumgroup.roleplay.core.Reference;

/**
 * Côté client : reçoit l'état de la page de connexion envoyé par le serveur. L'affichage de la page elle-même arrive
 * avec les pages web (voir {@code client/web}) ; ici on ne garde que le dernier état reçu.
 */
public final class AuthPage {

    private static volatile String state = "";

    private AuthPage() {
    }

    public static void accept(String json) {
        state = json;
        Reference.LOGGER.debug("État de la page de connexion reçu ({} caractères)", json.length());
    }

    /** Le dernier état reçu, ou une chaîne vide. */
    public static String state() {
        return state;
    }
}
