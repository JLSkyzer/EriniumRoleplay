package fr.eriniumgroup.roleplay.core.network;

import fr.eriniumgroup.roleplay.core.Reference;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

/**
 * Le canal réseau du mod, unique. Chaque fonctionnalité y enregistre ses paquets avec un bloc d'identifiants réservé :
 * protection 0 à 19, authentification 20 à 29, personnage 30 à 39, vêtements 40 à 49.
 */
public final class Network {

    private static final String VERSION = "1";

    public static final SimpleChannel CHANNEL =
            NetworkRegistry.newSimpleChannel(Reference.id("main"), () -> VERSION, VERSION::equals, VERSION::equals);

    private Network() {
    }
}
