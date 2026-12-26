package fr.eriniumgroup.roleplay.character.client;

import fr.eriniumgroup.roleplay.character.appearance.Appearance;
import fr.eriniumgroup.roleplay.character.clothing.Worn;
import fr.eriniumgroup.roleplay.character.clothing.client.ClothingStore;
import fr.eriniumgroup.roleplay.character.clothing.client.ClothingTextures;
import fr.eriniumgroup.roleplay.character.clothing.look.Look;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Ce qu'un joueur a sur lui à l'écran. Quand sa tenue ou son apparence change, l'ancienne reste dessinée tant que les
 * textures de la nouvelle ne sont pas toutes prêtes : on ne voit ni joueur dévêtu ni tenue à moitié mise. Le corps, la
 * main, les cheveux et les volumes passent tous par ici, sur le fil de rendu.
 */
public final class Dresser {

    /**
     * @param skin    la peau composée, {@code null} sans apparence ou tant qu'elle se compose
     * @param volumes la texture de chaque volume de {@code look}, {@code null} pour ceux qui manquent
     */
    public record Dressed(Look look, @Nullable ResourceLocation skin, ResourceLocation[] volumes) {
    }

    private static final Map<UUID, Dresser> PLAYERS = new HashMap<>();

    /** La dernière apparence et la dernière tenue vues complètes. */
    @Nullable
    private Appearance appearance;
    @Nullable
    private Look shown;

    /**
     * @param sharp   en haute définition
     * @param volumes le joueur est dessiné en entier : hors de vue (liste des joueurs), seule sa peau sert
     */
    Dressed dress(@Nullable Appearance next, List<Worn> worn, boolean sharp, boolean volumes) {
        Look look = Look.of(worn);
        Dressed now = fetch(next, look, sharp, volumes, true);
        if (complete(now, next, volumes)) {
            appearance = next;
            shown = look;
            return now;
        }
        if (shown != null) {
            Dressed before = fetch(appearance, shown, sharp, volumes, false);
            if (complete(before, appearance, volumes)) {
                return before;
            }
        }
        return now;
    }

    private static Dressed fetch(@Nullable Appearance a, Look look, boolean sharp, boolean volumes, boolean compose) {
        ResourceLocation skin = a == null ? null : AppearanceTextures.skin(a, look, sharp, compose);
        ResourceLocation[] textures = new ResourceLocation[look.volumes().size()];
        if (volumes) {
            for (int i = 0; i < textures.length; i++) {
                textures[i] = ClothingTextures.get(look.volumes().get(i), sharp, compose);
            }
        }
        return new Dressed(look, skin, textures);
    }

    private static boolean complete(Dressed dressed, @Nullable Appearance a, boolean volumes) {
        if (a != null && dressed.skin() == null) {
            return false;
        }
        if (volumes) {
            for (ResourceLocation texture : dressed.volumes()) {
                if (texture == null) {
                    return false;
                }
            }
        }
        return true;
    }

    /** {@code null} pour un joueur dont le mod n'a rien à dire : le jeu le dessine comme d'habitude. */
    @Nullable
    public static Dressed of(AbstractClientPlayer player) {
        return player instanceof PortraitPlayer portrait ? portrait.dressed() : of(player.getUUID());
    }

    @Nullable
    public static Dressed of(UUID player) {
        Appearance a = AppearanceStore.of(player);
        List<Worn> worn = ClothingStore.of(player);
        if (a == null && worn.isEmpty()) {
            return null;
        }
        Minecraft minecraft = Minecraft.getInstance();
        boolean present = minecraft.level != null && minecraft.level.getPlayerByUUID(player) != null;
        return PLAYERS.computeIfAbsent(player, id -> new Dresser())
                .dress(a, worn, AppearanceTextures.near(player), present);
    }

    static void clear() {
        PLAYERS.clear();
    }
}
