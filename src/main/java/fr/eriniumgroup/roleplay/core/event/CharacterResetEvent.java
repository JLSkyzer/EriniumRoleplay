package fr.eriniumgroup.roleplay.core.event;

import net.minecraft.server.MinecraftServer;
import net.minecraftforge.eventbus.api.Event;

import java.util.UUID;

/**
 * Les personnages d'un joueur viennent d'être effacés ({@code /wipe}). Ce qui leur est attaché ailleurs (argent, biens,
 * métier) s'efface en écoutant cet événement. Le joueur n'est pas forcément connecté.
 */
public class CharacterResetEvent extends Event {

    private final MinecraftServer server;
    private final UUID account;

    public CharacterResetEvent(MinecraftServer server, UUID account) {
        this.server = server;
        this.account = account;
    }

    public MinecraftServer server() {
        return server;
    }

    /** L'identifiant du compte Minecraft. */
    public UUID account() {
        return account;
    }
}
