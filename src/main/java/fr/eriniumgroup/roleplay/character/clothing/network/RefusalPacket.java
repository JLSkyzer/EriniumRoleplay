package fr.eriniumgroup.roleplay.character.clothing.network;

import net.minecraft.network.FriendlyByteBuf;

/** Un refus à afficher dans la garde-robe : une clé de traduction et, au besoin, la clé de son argument. */
public record RefusalPacket(String key, String argumentKey) {

    private static final int MAX = 128;

    static void encode(RefusalPacket packet, FriendlyByteBuf buffer) {
        buffer.writeUtf(packet.key, MAX);
        buffer.writeUtf(packet.argumentKey, MAX);
    }

    static RefusalPacket decode(FriendlyByteBuf buffer) {
        return new RefusalPacket(buffer.readUtf(MAX), buffer.readUtf(MAX));
    }
}
