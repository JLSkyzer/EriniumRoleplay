package fr.eriniumgroup.roleplay.character.network;

import fr.eriniumgroup.roleplay.character.appearance.Appearance;
import net.minecraft.network.FriendlyByteBuf;

import java.util.UUID;

/** De quoi un joueur a l'air ; texte vide : son skin Minecraft. */
public record AppearancePacket(UUID player, String json) {

    static void encode(AppearancePacket packet, FriendlyByteBuf buffer) {
        buffer.writeUUID(packet.player);
        buffer.writeUtf(packet.json, Appearance.MAX_JSON);
    }

    static AppearancePacket decode(FriendlyByteBuf buffer) {
        return new AppearancePacket(buffer.readUUID(), buffer.readUtf(Appearance.MAX_JSON));
    }
}
