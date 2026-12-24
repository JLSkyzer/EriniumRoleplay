package fr.eriniumgroup.roleplay.core.event;

import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;

/**
 * Le joueur est arrivé et plus rien ne le retient à l'entrée (connexion par mot de passe faite, ou pas demandée). Peut
 * être posté plusieurs fois pour le même joueur : qui l'écoute tient compte de ce qui est déjà fait.
 */
public class PlayerReadyEvent extends PlayerEvent {

    public PlayerReadyEvent(ServerPlayer player) {
        super(player);
    }
}
