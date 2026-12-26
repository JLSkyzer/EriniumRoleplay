package fr.eriniumgroup.roleplay.character.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.eriniumgroup.roleplay.character.appearance.Appearance;
import fr.eriniumgroup.roleplay.character.appearance.Catalog;
import fr.eriniumgroup.roleplay.character.clothing.client.ClothingTextures;
import fr.eriniumgroup.roleplay.core.Reference;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderNameTagEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Ce que le serveur dit au client sur les personnages : ouvrir, mettre à jour ou fermer la page, retenir l'apparence de
 * chaque joueur, montrer une carte. Tant que le joueur doit créer, choisir ou retoucher, la page revient d'elle-même si
 * quelque chose d'autre la remplace.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class CharacterClient {

    /** L'état qui impose la page, {@code null} en jeu. */
    @Nullable
    private static JsonObject wanted;

    private CharacterClient() {
    }

    public static void state(String json) {
        JsonObject state = object(json);
        Minecraft minecraft = Minecraft.getInstance();
        if (state == null || minecraft.player == null) {
            return;
        }
        if ("done".equals(state.get("phase").getAsString())) {
            wanted = null;
            if (minecraft.screen instanceof CharacterScreen screen && !screen.isCard()) {
                minecraft.setScreen(null);
            }
            // Un nouveau personnage peut arriver d'une autre dimension : l'écran de chargement a alors remplacé la page.
            if (state.has("created") && state.get("created").getAsBoolean()) {
                minecraft.gui.setOverlayMessage(Component.translatable("character.welcome"), false);
            }
            return;
        }
        wanted = state;
        if (minecraft.screen instanceof CharacterScreen screen && !screen.isCard()) {
            screen.update(state);
        } else {
            minecraft.setScreen(new CharacterScreen(state));
        }
    }

    public static void appearance(UUID player, String json) {
        // Normalisée : une pièce que ce client ne connaît pas est remplacée plutôt que laissée en trou.
        AppearanceStore.put(player, json.isEmpty() ? null
                : Appearance.parse(json).map(Catalog.get()::normalize).orElse(null));
    }

    public static void card(String json) {
        JsonObject card = object(json);
        Minecraft minecraft = Minecraft.getInstance();
        // Une carte ne recouvre ni la création ni un autre écran du jeu.
        if (card == null || minecraft.player == null || wanted != null || minecraft.screen != null) {
            return;
        }
        JsonObject state = new JsonObject();
        state.addProperty("phase", "card");
        state.addProperty("shown", card.has("shown"));
        state.add("card", card);
        minecraft.setScreen(new CharacterScreen(state));
    }

    static void release() {
        wanted = null;
    }

    @Nullable
    private static JsonObject object(String json) {
        try {
            return JsonParser.parseString(json).getAsJsonObject();
        } catch (RuntimeException e) {
            return null;
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || wanted == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null && !(minecraft.screen instanceof CharacterScreen)) {
            minecraft.setScreen(new CharacterScreen(wanted));
        }
    }

    /** Pas de pancarte de nom au-dessus d'un portrait. */
    @SubscribeEvent
    public static void onNameTag(RenderNameTagEvent event) {
        if (event.getEntity() instanceof PortraitPlayer) {
            event.setResult(Event.Result.DENY);
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        wanted = null;
        AppearanceStore.clear();
        Dresser.clear();
        AppearanceTextures.clear();
        ClothingTextures.clear();
    }
}
