package fr.eriniumgroup.roleplay.character.network;

import net.minecraft.network.FriendlyByteBuf;

/** Une demande de la page de création, en JSON borné. */
public record CharacterRequestPacket(String json) {

    public static final int MAX = 4096;

    static void encode(CharacterRequestPacket packet, FriendlyByteBuf buffer) {
        buffer.writeUtf(packet.json, MAX);
    }

    static CharacterRequestPacket decode(FriendlyByteBuf buffer) {
        return new CharacterRequestPacket(buffer.readUtf(MAX));
    }
}
