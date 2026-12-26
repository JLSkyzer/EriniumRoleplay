package fr.eriniumgroup.roleplay.character.clothing.client;

import fr.eriniumgroup.roleplay.character.clothing.Worn;
import fr.eriniumgroup.roleplay.core.Reference;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Ce que le serveur dit au client des vêtements : la tenue de chaque joueur et le dernier refus. */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ClothingStore {

    /** Un refus reçu : la clé du texte, celle de son argument (vide sans argument), l'instant de réception (ms). */
    public record Refusal(String key, String argumentKey, long at) {
    }

    private static final Map<UUID, List<Worn>> OUTFITS = new ConcurrentHashMap<>();
    @Nullable
    private static volatile Refusal lastRefusal;

    private ClothingStore() {
    }

    /** La tenue d'un joueur, vide si le serveur n'en a rien dit. */
    public static List<Worn> of(UUID player) {
        return OUTFITS.getOrDefault(player, List.of());
    }

    public static void put(UUID player, List<Worn> outfit) {
        if (outfit.isEmpty()) {
            OUTFITS.remove(player);
        } else {
            OUTFITS.put(player, List.copyOf(outfit));
        }
    }

    @Nullable
    public static Refusal lastRefusal() {
        return lastRefusal;
    }

    public static void refused(String key, String argumentKey) {
        lastRefusal = new Refusal(key, argumentKey, System.currentTimeMillis());
    }

    public static void clearRefusal() {
        lastRefusal = null;
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        OUTFITS.clear();
        lastRefusal = null;
    }
}
