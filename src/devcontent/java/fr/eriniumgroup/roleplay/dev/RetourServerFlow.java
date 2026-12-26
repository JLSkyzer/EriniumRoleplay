package fr.eriniumgroup.roleplay.dev;

import fr.eriniumgroup.roleplay.auth.AuthFeature;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Le côté serveur de l'essai de reconnexion ({@code -Derinium.probe=retour-serveur}, lancement {@code runServerRetour}) :
 * serveur dédié hors ligne, où la connexion par mot de passe s'active d'elle-même. Le client étant sur la même machine,
 * son adresse est « une adresse du serveur », jamais retenue en temps normal : l'essai, et lui seul, l'admet. Le serveur
 * s'arrête une minute après le départ du dernier joueur.
 */
@Mod.EventBusSubscriber(modid = "erinium_roleplay")
public final class RetourServerFlow {
    private static final Logger LOG = LogManager.getLogger("erinium-retour");

    private static boolean joined;
    private static int empty;

    private RetourServerFlow() {
    }

    @SubscribeEvent
    public static void onStarting(ServerStartingEvent event) {
        if (ProbeConfig.retourServer()) {
            AuthFeature.allowOwnAddressForTests(true);
            LOG.info("[retour] essai : les adresses de la machine sont admises pour la reconnexion");
        }
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent event) {
        if (!ProbeConfig.retourServer() || event.phase != TickEvent.Phase.END) {
            return;
        }
        int players = event.getServer().getPlayerList().getPlayerCount();
        joined |= players > 0;
        empty = joined && players == 0 ? empty + 1 : 0;
        if (empty == 20 * 60) {
            LOG.info("[retour] le joueur est parti : arrêt du serveur");
            event.getServer().halt(false);
        }
    }
}
