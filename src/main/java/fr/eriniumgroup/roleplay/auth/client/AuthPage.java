package fr.eriniumgroup.roleplay.auth.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.eriniumgroup.roleplay.auth.logic.AuthRules;
import fr.eriniumgroup.roleplay.auth.network.AuthRequestPacket;
import fr.eriniumgroup.roleplay.auth.network.AuthRequestPacket.Action;
import fr.eriniumgroup.roleplay.client.web.WebScreen;
import fr.eriniumgroup.roleplay.core.Reference;
import fr.eriniumgroup.roleplay.core.network.Network;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.GenericDirtMessageScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * La page de connexion côté client : reçoit l'état du serveur, l'affiche (avec les textes déjà traduits) et transmet
 * ce que le joueur tape. Tant que la connexion n'est pas faite, la page ne se ferme pas : elle revient d'elle-même si
 * quelque chose d'autre la remplace (écran de chargement du monde, conteneur refermé par le serveur…). Le changement
 * volontaire de mot de passe ({@code /motdepasse}) est au contraire fermable.
 *
 * <p>Ni la demande de la page ni les champs ne sont journalisés : le chemin va de {@code WebBridge} au paquet sans trace.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class AuthPage {

    private static final String URL = "mod://" + Reference.MOD_ID + "/auth/index.html";
    /** Deux champs de {@link AuthRequestPacket#MAX_FIELD} caractères, chacun au pire en {@code \}{@code uXXXX}, et l'enveloppe. */
    private static final int MAX_REQUEST = 2 * 6 * AuthRequestPacket.MAX_FIELD + 128;

    /** Le dernier état d'une session non connectée : la page doit rester ouverte tant qu'il est là. */
    private static volatile JsonObject wanted;

    private AuthPage() {
    }

    /** Un état reçu du serveur : ouvre la page si besoin, la met à jour, la ferme à la connexion. */
    public static void accept(String json) {
        JsonObject state;
        try {
            state = JsonParser.parseString(json).getAsJsonObject();
        } catch (RuntimeException e) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return;
        }
        if ("done".equals(text(state, "phase"))) {
            wanted = null;
            if (minecraft.screen instanceof Page page) {
                boolean changed = page.changeRequested;
                minecraft.setScreen(null);
                if (changed) {
                    minecraft.gui.setOverlayMessage(Component.translatable("auth.page.changed"), false);
                }
            }
            return;
        }
        wanted = bool(state, "free") ? null : state;
        if (minecraft.screen instanceof Page page) {
            page.update(state);
        } else {
            minecraft.setScreen(new Page(state));
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        JsonObject state = wanted;
        if (state == null) {
            return;
        }
        if (minecraft.player == null) {
            wanted = null; // déconnecté : la page de cette session n'a plus lieu d'être
        } else if (!(minecraft.screen instanceof Page)) {
            minecraft.setScreen(new Page(state));
        }
    }

    private static String text(JsonObject json, String key) {
        JsonElement element = json.get(key);
        return element == null || !element.isJsonPrimitive() ? "" : element.getAsString();
    }

    private static boolean bool(JsonObject json, String key) {
        JsonElement element = json.get(key);
        return element != null && element.isJsonPrimitive() && element.getAsBoolean();
    }

    private static final class Page extends WebScreen {
        private final Relay relay;
        private JsonObject state;
        private boolean changeRequested;

        private Page(JsonObject state) {
            this(state, new Relay());
        }

        private Page(JsonObject state, Relay relay) {
            super(Component.translatable("auth.page.title." + text(state, "phase")), URL, relay);
            this.state = state;
            this.relay = relay;
            relay.page = this;
        }

        @Override
        protected boolean closable() {
            return bool(state, "free");
        }

        private void leave() {
            if (closable()) {
                onClose();
            }
        }

        @Override
        protected void escapeWithoutBrowser() {
            quit();
        }

        /** Quitte le serveur, comme le fait le menu pause : le joueur gelé qui ne peut pas se connecter n'est pas enfermé. */
        private void quit() {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.level == null) {
                return;
            }
            wanted = null;
            boolean local = minecraft.isLocalServer();
            minecraft.level.disconnect();
            if (local) {
                minecraft.clearLevel(new GenericDirtMessageScreen(Component.translatable("menu.savingLevel")));
            } else {
                minecraft.clearLevel();
            }
            TitleScreen title = new TitleScreen();
            minecraft.setScreen(local ? title : new JoinMultiplayerScreen(title));
        }

        private void update(JsonObject next) {
            state = next;
            push(enriched().toString());
        }

        /** L'état du serveur plus ce que seul le client sait : les textes traduits, les limites, la langue. */
        private JsonObject enriched() {
            JsonObject copy = state.deepCopy();
            JsonObject strings = new JsonObject();
            for (String key : AuthPageKeys.ALL) {
                strings.addProperty(key, I18n.get(key));
            }
            copy.add("strings", strings);
            copy.addProperty("min", AuthRules.PASSWORD_MIN);
            copy.addProperty("max", AuthRules.PASSWORD_MAX);
            String language = Minecraft.getInstance().getLanguageManager().getSelected();
            copy.addProperty("lang", language.contains("_") ? language.substring(0, language.indexOf('_')) : language);
            return copy;
        }
    }

    /** Ce que la page demande : l'état au chargement, fermer, ou une demande d'authentification pour le serveur. */
    private static final class Relay implements WebScreen.Listener {
        private Page page;

        @Override
        public void onRequest(String request) {
            if (request.length() > MAX_REQUEST || page == null) {
                return;
            }
            JsonObject json;
            try {
                json = JsonParser.parseString(request).getAsJsonObject();
            } catch (RuntimeException e) {
                return;
            }
            switch (text(json, "a")) {
                case "ready" -> page.update(page.state);
                case "close" -> page.leave();
                case "quit" -> page.quit();
                case "register" -> send(Action.REGISTER, json);
                case "login" -> send(Action.LOGIN, json);
                case "change" -> send(Action.CHANGE, json);
                default -> { }
            }
        }

        private void send(Action action, JsonObject json) {
            char[] password = text(json, "p").toCharArray();
            char[] second = text(json, "s").toCharArray();
            if (password.length > AuthRequestPacket.MAX_FIELD || second.length > AuthRequestPacket.MAX_FIELD) {
                return;
            }
            if (action == Action.CHANGE) {
                page.changeRequested = true;
            }
            Network.CHANNEL.sendToServer(new AuthRequestPacket(action, password, second));
        }
    }
}
