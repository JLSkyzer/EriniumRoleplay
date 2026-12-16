package fr.eriniumgroup.roleplay.auth.network;

import net.minecraft.network.FriendlyByteBuf;

/** Serveur vers client : l'état de la page de connexion, en JSON (mode, résultat de la dernière demande, délai restant). */
public record AuthStatePacket(String json) {

    public static final int MAX_LENGTH = 2048;

    public void encode(FriendlyByteBuf buf) {
        buf.writeUtf(json, MAX_LENGTH);
    }

    public static AuthStatePacket decode(FriendlyByteBuf buf) {
        return new AuthStatePacket(buf.readUtf(MAX_LENGTH));
    }
}
