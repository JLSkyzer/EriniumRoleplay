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
