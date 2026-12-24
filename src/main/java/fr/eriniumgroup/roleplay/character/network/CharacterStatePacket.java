package fr.eriniumgroup.roleplay.character.network;

import net.minecraft.network.FriendlyByteBuf;

/** L'étape du joueur et ce que sa page affiche. */
public record CharacterStatePacket(String json) {

    public static final int MAX = 32767;

    static void encode(CharacterStatePacket packet, FriendlyByteBuf buffer) {
        buffer.writeUtf(packet.json, MAX);
    }

    static CharacterStatePacket decode(FriendlyByteBuf buffer) {
        return new CharacterStatePacket(buffer.readUtf(MAX));
    }
}
