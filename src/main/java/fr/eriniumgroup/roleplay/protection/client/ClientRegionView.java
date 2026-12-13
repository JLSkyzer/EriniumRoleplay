package fr.eriniumgroup.roleplay.protection.client;

import fr.eriniumgroup.roleplay.core.network.Network;
import fr.eriniumgroup.roleplay.protection.network.RegionViewPacket;
import fr.eriniumgroup.roleplay.protection.network.ShowRegionsPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;

/** Ce que le client sait des régions à montrer : allumé ou éteint, et la dernière liste reçue du serveur. */
public final class ClientRegionView {

    private static boolean shown;
    private static boolean announceIfEmpty;
    @Nullable
    private static RegionViewPacket view;

    private ClientRegionView() {
    }

    public static void toggle() {
        setShown(!shown);
    }

    public static void setShown(boolean show) {
        if (Minecraft.getInstance().player == null) {
            return;
        }
        shown = show;
        announceIfEmpty = show;
        view = null;
        Network.CHANNEL.sendToServer(new ShowRegionsPacket(show));
        tell(show ? "Régions affichées" : "Régions masquées");
    }

    public static void accept(RegionViewPacket packet) {
        // Un envoi parti avant qu'on masque peut arriver après.
        if (!shown) {
            return;
        }
        view = packet;
        if (announceIfEmpty && packet.regions().isEmpty()) {
            tell("Aucune région à afficher ici");
        }
        announceIfEmpty = false;
    }

    /** À la déconnexion : l'affichage repart éteint. */
    static void clear() {
        shown = false;
        view = null;
    }

    @Nullable
    static RegionViewPacket view() {
        return view;
    }

    private static void tell(String message) {
        if (Minecraft.getInstance().player != null) {
            Minecraft.getInstance().player.displayClientMessage(Component.literal(message), true);
        }
    }
}
