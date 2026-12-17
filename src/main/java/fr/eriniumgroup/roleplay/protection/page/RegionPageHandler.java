package fr.eriniumgroup.roleplay.protection.page;

import com.google.gson.JsonObject;
import net.minecraft.network.chat.Component;
import fr.eriniumgroup.roleplay.core.network.Network;
import fr.eriniumgroup.roleplay.protection.ProtectionFeature;
import fr.eriniumgroup.roleplay.protection.logic.PageRequest;
import fr.eriniumgroup.roleplay.protection.logic.RequestBudget;
import fr.eriniumgroup.roleplay.protection.logic.TickGuard;
import fr.eriniumgroup.roleplay.protection.network.PageStatePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Répond aux demandes de la page et lui renvoie l'état quand il change, tant qu'elle est ouverte. Personne ne
 * regarde : rien n'est calculé. Fil du serveur seulement.
 */
public final class RegionPageHandler {

    private static final int INTERVAL = 20;
    private static final RequestBudget BUDGET = new RequestBudget(10);
    private static final Map<UUID, Watcher> WATCHERS = new HashMap<>();

    /** Une page ouverte : ce qu'elle montre et ce qu'elle a reçu en dernier. */
    private static final class Watcher {
        private String world = "";
        private String chosen;
        private String sent;
        private int next;
    }

    private RegionPageHandler() {
    }

    public static void receive(ServerPlayer player, String json) {
        if (!ProtectionFeature.isRunning()
                || !BUDGET.allow(player.getUUID(), player.getServer().getTickCount())) {
            return;
        }
        PageRequest.parse(json).ifPresent(request ->
                TickGuard.run("page des regions", () -> handle(player, request)));
    }

    private static void handle(ServerPlayer player, PageRequest request) {
        UUID id = player.getUUID();
        switch (request.action()) {
            case OPEN -> {
                Watcher watcher = new Watcher();
                WATCHERS.put(id, watcher);
                follow(watcher, request);
                send(player, watcher, true);
            }
            case CLOSE -> WATCHERS.remove(id);
            case SELECT -> {
                Watcher watcher = WATCHERS.get(id);
                if (watcher != null) {
                    follow(watcher, request);
                    send(player, watcher, false);
                }
            }
            default -> {
                RegionPageActions.Result result = RegionPageActions.apply(player, request);
                JsonObject message = new JsonObject();
                message.addProperty("t", "message");
                message.addProperty("ok", result.ok());
                message.add("texte", Component.Serializer.toJsonTree(result.message()));
                transmit(player, message.toString());
                Watcher watcher = WATCHERS.get(id);
                if (watcher != null) {
                    if (result.choisie() != null) {
                        watcher.chosen = result.choisie();
                    }
                    // Au tick suivant, même sans changement : un refus laisse un champ à remettre d'aplomb.
                    watcher.sent = null;
                    watcher.next = player.getServer().getTickCount() + 1;
                }
            }
        }
    }

    private static void follow(Watcher watcher, PageRequest request) {
        watcher.world = request.monde();
        watcher.chosen = request.region().isEmpty() ? null : request.region();
    }

    private static void send(ServerPlayer player, Watcher watcher, boolean catalogue) {
        JsonObject state = RegionPageState.build(player, watcher.world, watcher.chosen, catalogue);
        watcher.world = state.get("monde").getAsString();
        watcher.next = player.getServer().getTickCount() + INTERVAL;
        transmit(player, state.toString());
        state.remove("flags");
        watcher.sent = state.toString();
    }

    private static void refresh(ServerPlayer player, Watcher watcher) {
        watcher.next = player.getServer().getTickCount() + INTERVAL;
        String state = RegionPageState.build(player, watcher.world, watcher.chosen, false).toString();
        if (!state.equals(watcher.sent)) {
            watcher.sent = state;
            transmit(player, state);
        }
    }

    private static void transmit(ServerPlayer player, String json) {
        Network.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new PageStatePacket(json));
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !ProtectionFeature.isRunning()) {
            return;
        }
        int now = event.getServer().getTickCount();
        WATCHERS.forEach((id, watcher) -> {
            ServerPlayer player = now >= watcher.next ? event.getServer().getPlayerList().getPlayer(id) : null;
            if (player != null) {
                TickGuard.run("page des regions", () -> refresh(player, watcher));
            }
        });
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        WATCHERS.remove(event.getEntity().getUUID());
        BUDGET.forget(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        WATCHERS.clear();
        BUDGET.clear();
    }
}
