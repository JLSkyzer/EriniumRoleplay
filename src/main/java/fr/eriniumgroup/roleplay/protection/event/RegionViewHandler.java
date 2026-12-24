package fr.eriniumgroup.roleplay.protection.event;

import com.sk89q.worldguard.LocalPlayer;
import com.sk89q.worldguard.protection.managers.RegionManager;
import fr.eriniumgroup.roleplay.core.network.Network;
import fr.eriniumgroup.roleplay.protection.ProtectionFeature;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeLocalPlayer;
import fr.eriniumgroup.roleplay.protection.logic.RegionShape;
import fr.eriniumgroup.roleplay.protection.logic.RegionViewRules;
import fr.eriniumgroup.roleplay.protection.logic.TickGuard;
import fr.eriniumgroup.roleplay.protection.network.RegionViewPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Envoie à chaque joueur qui les affiche les régions qu'il a le droit de voir, quand la liste change. La relire chaque
 * seconde couvre la création, la suppression, la priorité et les membres sans rien brancher sur les commandes.
 */
public final class RegionViewHandler {

    private static final int INTERVAL = 20;
    private static final String SEE_ALL = "worldguard.region.view";

    /** Touché par le seul fil du serveur. */
    private static final Map<UUID, Viewer> VIEWERS = new HashMap<>();

    private static final class Viewer {
        private boolean shown;
        /** Conservé quand on masque : marteler la touche ne fait pas recalculer plus souvent. */
        private int next;
        private RegionViewPacket sent;
    }

    private RegionViewHandler() {
    }

    public static void setShown(ServerPlayer player, boolean show) {
        Viewer viewer = VIEWERS.computeIfAbsent(player.getUUID(), id -> new Viewer());
        viewer.shown = show;
        // Le client vide sa liste à chaque demande, même déjà allumé (« voir en jeu ») : la lui renvoyer.
        viewer.sent = null;
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !ProtectionFeature.isRunning()) {
            return;
        }
        int now = event.getServer().getTickCount();
        VIEWERS.forEach((id, viewer) -> {
            ServerPlayer player = viewer.shown && now >= viewer.next
                    ? event.getServer().getPlayerList().getPlayer(id) : null;
            if (player != null) {
                viewer.next = now + INTERVAL;
                TickGuard.run("affichage des regions", () -> update(player, viewer));
            }
        });
    }

    private static void update(ServerPlayer player, Viewer viewer) {
        RegionManager regions = ProtectionFeature.regions(player.serverLevel());
        LocalPlayer local = ForgeLocalPlayer.of(player);
        boolean all = local.hasPermission(SEE_ALL);
        List<RegionShape> shapes = regions == null ? List.of() : RegionViewRules.select(regions.getRegions().values(),
                region -> all || region.isMember(local), player.getX(), player.getZ());
        RegionViewPacket view = new RegionViewPacket(player.level().dimension().location(), shapes);
        if (!view.equals(viewer.sent)) {
            viewer.sent = view;
            Network.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), view);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        VIEWERS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        VIEWERS.clear();
    }
}
