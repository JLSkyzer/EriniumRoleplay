package fr.eriniumgroup.roleplay.core.event;

import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;

/**
 * Le mod vient de placer le joueur ailleurs sans qu'il s'y soit déplacé (changement de personnage) : qui juge les
 * déplacements repart de sa nouvelle position au lieu de le ramener.
 */
public class PlayerRelocatedEvent extends PlayerEvent {

    public PlayerRelocatedEvent(ServerPlayer player) {
        super(player);
    }
}
