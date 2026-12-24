package fr.eriniumgroup.roleplay.character.network;

import net.minecraft.network.FriendlyByteBuf;

/** Une carte d'identité à regarder. */
public record CardPacket(String json) {

    public static final int MAX = 4096;

    static void encode(CardPacket packet, FriendlyByteBuf buffer) {
        buffer.writeUtf(packet.json, MAX);
    }

    static CardPacket decode(FriendlyByteBuf buffer) {
        return new CardPacket(buffer.readUtf(MAX));
    }
}
