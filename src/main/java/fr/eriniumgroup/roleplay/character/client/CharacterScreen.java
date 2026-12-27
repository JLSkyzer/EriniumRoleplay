package fr.eriniumgroup.roleplay.character.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.math.Axis;
import fr.eriniumgroup.mcef.client.web.WebScreen;
import fr.eriniumgroup.roleplay.character.appearance.Appearance;
import fr.eriniumgroup.roleplay.character.appearance.Catalog;
import fr.eriniumgroup.roleplay.character.clothing.Worn;
import fr.eriniumgroup.roleplay.character.clothing.client.ClothingStore;
import fr.eriniumgroup.roleplay.character.network.CharacterRequestPacket;
import fr.eriniumgroup.roleplay.client.ClientExits;
import fr.eriniumgroup.roleplay.client.web.RoleplayPages;
import fr.eriniumgroup.roleplay.core.network.Network;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import org.joml.Quaternionf;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * L'écran des personnages : une page transparente par-dessus un studio que le jeu dessine. La page dit où mettre chaque
 * personnage ; il est rendu par Minecraft lui-même, comme les autres joueurs le verront. Création, choix et retouche ne
 * se ferment pas ; la carte d'identité, si.
 */
public final class CharacterScreen extends WebScreen {

    private static final String PATH = "character/index.html";
    private static final int MAX_REQUEST = 4096;
    /** Ce que la page envoie au serveur telle quelle. */
    private static final Set<String> FOR_SERVER = Set.of("create", "select", "new", "back", "edit", "cancel");

    /** L'angle de présentation : de face, à peine tourné. */
    private static final float FRONT = 20;

    /** Un emplacement de personnage demandé par la page, en pixels de la page. */
    private record View(String key, String focus, int x, int y, int width, int height) {
    }

    private final Relay relay;
    private JsonObject state;
    private final List<View> views = new ArrayList<>();
    private Appearance preview;
    /** Un portrait par emplacement : chacun garde ses textures pendant que les suivantes se composent. */
    private final Map<String, PortraitPlayer> portraits = new HashMap<>();
    private float turn = FRONT;
    private float zoom = 1;

    CharacterScreen(JsonObject state) {
        this(state, new Relay());
    }

    private CharacterScreen(JsonObject state, Relay relay) {
        super(RoleplayPages.PAGES, Component.translatable("character.page.title"), PATH, relay);
        this.state = state;
        this.relay = relay;
        relay.screen = this;
        preview = startingAppearance(state);
    }

    boolean isCard() {
        return "card".equals(state.get("phase").getAsString());
    }

    @Override
    protected boolean closable() {
        return isCard();
    }

    @Override
    protected boolean transparent() {
        return true;
    }

    @Override
    protected Component unavailableHint() {
        // Page qu'on ne ferme pas : le joueur retenu doit savoir qu'Échap lui fait quitter le serveur.
        return closable() ? super.unavailableHint() : Component.translatable("gui.erinium_roleplay.web.patienter");
    }

    @Override
    protected void escapeWithoutBrowser() {
        quit();
    }

    private void quit() {
        CharacterClient.release();
        ClientExits.leaveServer();
    }

    void update(JsonObject next) {
        boolean sameStep = next.get("phase").equals(state.get("phase"));
        state = next;
        if (!sameStep) {
            preview = startingAppearance(next);
        }
        push(enriched().toString());
    }

    private static Appearance startingAppearance(JsonObject state) {
        Catalog catalog = Catalog.get();
        if (state.has("appearance")) {
            return Appearance.fromJson(state.getAsJsonObject("appearance")).map(catalog::normalize)
                    .orElseGet(() -> catalog.initial("m"));
        }
        return catalog.initial("m");
    }

    /** L'état du serveur plus ce que seul le client sait : textes, catalogue, langue. */
    private JsonObject enriched() {
        JsonObject copy = state.deepCopy();
        copy.add("strings", RoleplayPages.PAGES.texts("character."));
        copy.add("catalog", catalogJson());
        copy.add("initial", preview.toJson());
        String language = Minecraft.getInstance().getLanguageManager().getSelected();
        copy.addProperty("lang", language.contains("_") ? language.substring(0, language.indexOf('_')) : language);
        return copy;
    }

    private static JsonObject catalogJson() {
        try (InputStream in = Catalog.class.getResourceAsStream(Catalog.ROOT + "catalog.json")) {
            if (in == null) {
                throw new IllegalStateException("catalogue d'apparence absent du mod");
            }
            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(reader).getAsJsonObject();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // ------------------------------------------------------------------------------------------------ page

    private void request(String request) {
        if (request.length() > MAX_REQUEST) {
            return;
        }
        JsonObject json;
        String action;
        try {
            json = JsonParser.parseString(request).getAsJsonObject();
            action = json.get("a").getAsString();
        } catch (RuntimeException e) {
            return;
        }
        if (FOR_SERVER.contains(action)) {
            Network.CHANNEL.sendToServer(new CharacterRequestPacket(request));
            return;
        }
        switch (action) {
            case "ready" -> push(enriched().toString());
            case "preview" -> Appearance.fromJson(json.getAsJsonObject("appearance"))
                    .ifPresent(a -> preview = Catalog.get().normalize(a));
            case "random" -> {
                preview = Catalog.get().random(json.get("sex").getAsString(), new Random());
                JsonObject answer = new JsonObject();
                answer.add("random", preview.toJson());
                push(answer.toString());
            }
            case "view" -> readViews(json.getAsJsonArray("views"));
            case "turn" -> turn += json.get("dx").getAsFloat() * 0.6f;
            case "zoom" -> zoom = Math.max(0.7f, Math.min(2.0f, zoom + json.get("d").getAsFloat() * 0.15f));
            case "close" -> {
                if (isCard()) {
                    onClose();
                }
            }
            case "quit" -> quit();
            default -> { }
        }
    }

    private void readViews(JsonArray array) {
        List<View> next = new ArrayList<>();
        for (JsonElement element : array) {
            JsonObject v = element.getAsJsonObject();
            JsonArray r = v.getAsJsonArray("rect");
            next.add(new View(v.get("key").getAsString(), v.get("focus").getAsString(), r.get(0).getAsInt(),
                    r.get(1).getAsInt(), r.get(2).getAsInt(), r.get(3).getAsInt()));
        }
        // Un changement d'onglet recadre : ni le grossissement ni l'angle choisis ne suivent, sinon on choisirait un
        // visage en regardant une nuque.
        if (views.size() != next.size() || !next.isEmpty() && !views.isEmpty() && !views.get(0).focus().equals(next.get(0).focus())) {
            zoom = 1;
            turn = FRONT;
        }
        views.clear();
        views.addAll(next);
    }

    /** Ce que le serveur dit du personnage d'un emplacement : la carte ou un personnage à choisir, sinon {@code null}. */
    @Nullable
    private JsonObject sourceFor(String key) {
        if ("card".equals(key) && state.has("card")) {
            return state.getAsJsonObject("card");
        }
        if (!"me".equals(key) && state.has("characters")) {
            for (JsonElement element : state.getAsJsonArray("characters")) {
                if (element.getAsJsonObject().get("id").getAsString().equals(key)) {
                    return element.getAsJsonObject();
                }
            }
        }
        return null;
    }

    /** L'apparence à montrer pour un emplacement : celle en cours d'édition, de la carte ou d'un personnage à choisir. */
    private Appearance appearanceFor(@Nullable JsonObject source) {
        if (source == null) {
            return preview;
        }
        return Appearance.fromJson(source.getAsJsonObject("appearance")).map(Catalog.get()::normalize).orElse(preview);
    }

    /** La tenue à montrer : celle qu'on porte pendant une retouche, aucune pour un personnage qui se crée. */
    private List<Worn> outfitFor(@Nullable JsonObject source) {
        if (source != null) {
            return Worn.fromJson(source.get("outfit"));
        }
        return "edit".equals(state.get("phase").getAsString()) && minecraft.player != null
                ? ClothingStore.of(minecraft.player.getUUID()) : List.of();
    }

    // ------------------------------------------------------------------------------------------------ rendu

    @Override
    protected void renderUnder(GuiGraphics graphics, float partialTick) {
        if (isCard()) {
            renderBackground(graphics);
        } else {
            // Le studio : un ciel de fin de journée sur la rivière, et le sol.
            graphics.fillGradient(0, 0, width, height * 3 / 4, 0xFF22303E, 0xFF51697A);
            graphics.fillGradient(0, height * 3 / 4, width, height, 0xFF2E2A2A, 0xFF17171A);
        }
        if (minecraft.level == null) {
            return;
        }
        double scale = minecraft.getWindow().getGuiScale();
        for (View view : views) {
            draw(graphics, view, scale);
        }
    }

    private void draw(GuiGraphics graphics, View view, double guiScale) {
        int left = (int) Math.round(view.x() / guiScale), top = (int) Math.round(view.y() / guiScale);
        int w = (int) Math.round(view.width() / guiScale), h = (int) Math.round(view.height() / guiScale);
        if (w <= 0 || h <= 0) {
            return;
        }
        PortraitPlayer portrait = portraits.get(view.key());
        if (portrait == null || portrait.level() != minecraft.level) {
            portrait = new PortraitPlayer(minecraft.level, preview);
            portraits.put(view.key(), portrait);
        }
        JsonObject source = sourceFor(view.key());
        portrait.appearance(appearanceFor(source));
        portrait.outfit(outfitFor(source));
        // Hauteur visible en blocs et hauteur du centre visé au-dessus des pieds.
        float visible, center;
        boolean self = "me".equals(view.key());
        switch (view.focus()) {
            case "face" -> { visible = 0.72f; center = 1.66f; }
            case "head" -> { visible = 1.05f; center = 1.62f; }
            case "photo" -> { visible = 0.80f; center = 1.58f; }
            default -> { visible = 2.2f; center = 0.95f; }
        }
        if (self && !"photo".equals(view.focus())) {
            visible /= zoom;
        }
        int size = Math.max(1, Math.round(h / visible));
        int x = left + w / 2;
        int y = top + h / 2 + Math.round(center * size);
        float yaw = "photo".equals(view.focus()) ? 0 : turn;
        portrait.yBodyRot = portrait.yBodyRotO = 180 + yaw;
        portrait.setYRot(180 + yaw);
        portrait.yHeadRot = portrait.yHeadRotO = 180 + yaw;
        portrait.setXRot(0);
        portrait.xRotO = 0;
        graphics.enableScissor(left, top, left + w, top + h);
        Quaternionf pose = Axis.ZP.rotationDegrees(180);
        // Le portrait a de l'épaisseur : assez en avant pour que le fond n'en coupe pas l'arrière en gros plan.
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, size);
        InventoryScreen.renderEntityInInventory(graphics, x, y, size, pose, null, portrait);
        graphics.pose().popPose();
        graphics.disableScissor();
    }

    private static final class Relay implements WebScreen.Listener {
        private CharacterScreen screen;

        @Override
        public void onRequest(String request) {
            if (screen != null) {
                screen.request(request);
            }
        }
    }
}
