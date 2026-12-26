package fr.eriniumgroup.roleplay.character.client;

import com.mojang.authlib.GameProfile;
import fr.eriniumgroup.roleplay.character.appearance.Appearance;
import fr.eriniumgroup.roleplay.character.clothing.Worn;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.PlayerModelPart;

import java.util.List;
import java.util.UUID;

/**
 * Un joueur qui n'est pas là : le modèle qu'on dessine dans l'éditeur, sur la carte, au choix du personnage et pour
 * essayer une tenue. Il porte l'apparence et la tenue qu'on lui donne.
 */
public class PortraitPlayer extends RemotePlayer {

    private Appearance appearance;
    private List<Worn> outfit = List.of();
    private final Dresser dresser = new Dresser();
    /** Le dernier skin composé, gardé à l'écran pendant que le suivant se compose. */
    private ResourceLocation shown;
    /** De même pour les cheveux, la barbe et la moustache. */
    private final HairLayer.Strand[] strands = new HairLayer.Strand[3];

    public PortraitPlayer(ClientLevel level, Appearance appearance) {
        super(level, new GameProfile(UUID.randomUUID(), ""));
        this.appearance = appearance;
    }

    public Appearance appearance() {
        return appearance;
    }

    public void appearance(Appearance next) {
        appearance = next;
    }

    public List<Worn> outfit() {
        return outfit;
    }

    public void outfit(List<Worn> next) {
        outfit = List.copyOf(next);
    }

    /** La tenue et ses textures. */
    public Dresser.Dressed dressed() {
        return dresser.dress(appearance, outfit, sharp(), true);
    }

    /** Un portrait se regarde de près : haute définition. */
    protected boolean sharp() {
        return true;
    }

    /** La coiffure à dessiner à cet emplacement : la précédente tant que la nouvelle se compose. */
    HairLayer.Strand strand(int slot, String id) {
        if (id.isEmpty()) {
            strands[slot] = null;
            return null;
        }
        ResourceLocation texture = AppearanceTextures.hair(id, appearance);
        if (texture != null) {
            strands[slot] = new HairLayer.Strand(id, texture);
        }
        return strands[slot];
    }

    @Override
    public ResourceLocation getSkinTextureLocation() {
        ResourceLocation texture = dressed().skin();
        if (texture != null) {
            shown = texture;
        }
        return shown != null ? shown : DefaultPlayerSkin.getDefaultSkin(getUUID());
    }

    @Override
    public String getModelName() {
        return "default";
    }

    @Override
    public boolean isModelPartShown(PlayerModelPart part) {
        return part != PlayerModelPart.CAPE;
    }
}
