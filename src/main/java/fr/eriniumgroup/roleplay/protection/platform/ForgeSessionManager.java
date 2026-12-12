package fr.eriniumgroup.roleplay.protection.platform;

import com.sk89q.worldguard.session.AbstractSessionManager;

/**
 * Sessions des joueurs. Les gestionnaires d'entree et de sortie (messages, soins, mode de jeu) seront alimentes avec
 * la seconde partie du plan ; ici la session sert au contournement des protections.
 */
public final class ForgeSessionManager extends AbstractSessionManager {

    @Override
    public void resetAllStates() {
        // Aucun etat par joueur n'est encore alimente (voir la seconde partie du plan).
    }
}
