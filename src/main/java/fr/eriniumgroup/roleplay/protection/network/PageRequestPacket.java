package fr.eriniumgroup.roleplay.protection.network;

import fr.eriniumgroup.roleplay.protection.logic.PageRequest;
import net.minecraft.network.FriendlyByteBuf;

/** Client vers serveur : une demande de la page des régions, telle qu'elle l'a écrite. */
public record PageRequestPacket(String json) {

    public void encode(FriendlyByteBuf buf) {
        buf.writeUtf(json, PageRequest.MAX_LENGTH);
    }

    public static PageRequestPacket decode(FriendlyByteBuf buf) {
        return new PageRequestPacket(buf.readUtf(PageRequest.MAX_LENGTH));
    }
}
