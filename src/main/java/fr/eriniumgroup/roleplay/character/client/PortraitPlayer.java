package fr.eriniumgroup.roleplay.character.client;

import com.mojang.authlib.GameProfile;
import fr.eriniumgroup.roleplay.character.appearance.Appearance;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.PlayerModelPart;

import java.util.UUID;

/** Un joueur qui n'est pas dans le monde : le modèle qu'on dessine dans l'éditeur, sur la carte et au choix du personnage. */
public final class PortraitPlayer extends RemotePlayer {

    private Appearance appearance;
    /** Le dernier skin composé, gardé à l'écran pendant que le suivant se compose. */
    private ResourceLocation shown;
    /** De même pour les cheveux, la barbe et la moustache. */
    private final HairLayer.Worn[] worn = new HairLayer.Worn[3];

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

    /** La coiffure à dessiner à cet emplacement : la précédente tant que la nouvelle se compose. */
    HairLayer.Worn worn(int slot, String id) {
        if (id.isEmpty()) {
            worn[slot] = null;
            return null;
        }
        ResourceLocation texture = AppearanceTextures.hair(id, appearance);
        if (texture != null) {
            worn[slot] = new HairLayer.Worn(id, texture);
        }
        return worn[slot];
    }

    @Override
    public ResourceLocation getSkinTextureLocation() {
        ResourceLocation texture = AppearanceTextures.skin(appearance);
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
