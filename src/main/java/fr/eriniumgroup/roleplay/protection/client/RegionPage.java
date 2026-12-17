package fr.eriniumgroup.roleplay.protection.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.eriniumgroup.roleplay.client.web.PageTexts;
import fr.eriniumgroup.roleplay.client.web.WebScreen;
import fr.eriniumgroup.roleplay.core.Reference;
import fr.eriniumgroup.roleplay.core.network.Network;
import fr.eriniumgroup.roleplay.protection.logic.PageRequest;
import fr.eriniumgroup.roleplay.protection.network.PageRequestPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** La page des régions côté client : l'ouvre, et fait passer les messages entre elle et le serveur. */
public final class RegionPage {

    private static final String URL = "mod://" + Reference.MOD_ID + "/regions/index.html";

    private RegionPage() {
    }

    public static void open() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null) {
            minecraft.setScreen(new Page(new Relay()));
        }
    }

    /** Un message du serveur pour la page ; ignoré si elle n'est pas ouverte. */
    public static void accept(String json) {
        if (Minecraft.getInstance().screen instanceof Page page) {
            // Relu puis réécrit : la page exécute ce texte, il ne doit pouvoir contenir que des données.
            page.push(translate(JsonParser.parseString(json).getAsJsonObject()).toString());
        }
    }

    /** La réponse à une demande arrive en clé ({@code texte} : un composant) : la page ne reçoit qu'une phrase. */
    private static JsonObject translate(JsonObject message) {
        JsonElement texte = message.get("texte");
        if (texte != null && texte.isJsonObject()) {
            Component component = Component.Serializer.fromJson(texte);
            message.addProperty("texte", component == null ? "" : component.getString());
        }
        return message;
    }

    private static final class Page extends WebScreen {
        private Page(Relay relay) {
            super(Component.translatable("key.erinium_roleplay.page"), URL, relay);
            relay.page = this;
        }
    }

    /** Ce que la page demande. Fermer et « Voir en jeu » se traitent ici ; le reste part au serveur. */
    private static final class Relay implements WebScreen.Listener {
        private Page page;

        @Override
        public void onRequest(String request) {
            if (request.length() > PageRequest.MAX_LENGTH) {
                return;
            }
            switch (action(request)) {
                case "open" -> {
                    // La page n'a aucun texte : elle les reçoit avant que le serveur ne lui envoie son premier état.
                    page.push(texts());
                    Network.CHANNEL.sendToServer(new PageRequestPacket(request));
                }
                case "fermer" -> page.onClose();
                case "voir" -> {
                    page.onClose();
                    ClientRegionView.setShown(true);
                }
                default -> Network.CHANNEL.sendToServer(new PageRequestPacket(request));
            }
        }

        @Override
        public void onClosed() {
            // Aussi appelé pendant une déconnexion : plus de serveur à prévenir.
            if (Minecraft.getInstance().getConnection() != null) {
                Network.CHANNEL.sendToServer(new PageRequestPacket("{\"a\":\"close\"}"));
            }
        }

        private static String texts() {
            JsonObject message = new JsonObject();
            message.addProperty("t", "textes");
            message.add("textes", PageTexts.translated("cadastre.page."));
            return message.toString();
        }

        private static String action(String request) {
            try {
                JsonElement action = JsonParser.parseString(request).getAsJsonObject().get("a");
                return action == null ? "" : action.getAsString();
            } catch (RuntimeException e) {
                return "";
            }
        }
    }
}
