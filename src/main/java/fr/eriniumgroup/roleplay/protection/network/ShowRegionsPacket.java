package fr.eriniumgroup.roleplay.protection.network;

import net.minecraft.network.FriendlyByteBuf;

/** Client vers serveur : le joueur affiche ou masque les régions. */
public record ShowRegionsPacket(boolean show) {

    void encode(FriendlyByteBuf buf) {
        buf.writeBoolean(show);
    }

    static ShowRegionsPacket decode(FriendlyByteBuf buf) {
        return new ShowRegionsPacket(buf.readBoolean());
    }
}
