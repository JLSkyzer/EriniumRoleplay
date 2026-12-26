package fr.eriniumgroup.roleplay.character.clothing.network;

import fr.eriniumgroup.roleplay.character.clothing.ClothingSlot;
import fr.eriniumgroup.roleplay.character.clothing.Worn;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Ce que porte un joueur, dans l'ordre des emplacements. */
public record OutfitPacket(UUID player, List<Worn> outfit) {

    static void encode(OutfitPacket packet, FriendlyByteBuf buffer) {
        buffer.writeUUID(packet.player);
        buffer.writeVarInt(packet.outfit.size());
        for (Worn worn : packet.outfit) {
            buffer.writeUtf(worn.piece(), Worn.MAX_ID);
            buffer.writeVarInt(worn.variant());
        }
    }

    static OutfitPacket decode(FriendlyByteBuf buffer) {
        UUID player = buffer.readUUID();
        int count = buffer.readVarInt();
        if (count < 0 || count > ClothingSlot.values().length) {
            throw new IllegalStateException("tenue de " + count + " pièces");
        }
        List<Worn> outfit = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            outfit.add(new Worn(buffer.readUtf(Worn.MAX_ID), buffer.readVarInt()));
        }
        return new OutfitPacket(player, List.copyOf(outfit));
    }
}
