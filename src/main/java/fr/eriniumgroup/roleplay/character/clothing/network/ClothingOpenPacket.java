package fr.eriniumgroup.roleplay.character.clothing.network;

import net.minecraft.network.FriendlyByteBuf;

/** Le joueur demande à ouvrir sa garde-robe (bouton de l'inventaire ou touche). */
public record ClothingOpenPacket() {

    static void encode(ClothingOpenPacket packet, FriendlyByteBuf buffer) {
    }

    static ClothingOpenPacket decode(FriendlyByteBuf buffer) {
        return new ClothingOpenPacket();
    }
}
