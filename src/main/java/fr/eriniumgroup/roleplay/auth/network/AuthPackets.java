package fr.eriniumgroup.roleplay.auth.network;

import fr.eriniumgroup.roleplay.auth.client.AuthPage;
import fr.eriniumgroup.roleplay.core.network.Network;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;

import java.util.function.BiConsumer;

/**
 * Les paquets de l'authentification : identifiants 20 et 21, dans la plage 20 à 29 réservée par {@code ARCHITECTURE.md}.
 * {@link AuthGate} laisse passer, pour une session non connectée, exactement cette plage et rien d'autre du canal du mod.
 */
public final class AuthPackets {

    /** Premier et dernier identifiants de la plage réservée à l'authentification. */
    public static final int FIRST_ID = 20;
    public static final int LAST_ID = 29;

    private AuthPackets() {
    }

    /** {@code onRequest} reçoit chaque demande sur le fil serveur, avec le joueur qui l'a envoyée. */
    public static void register(BiConsumer<ServerPlayer, AuthRequestPacket> onRequest) {
        Network.CHANNEL.messageBuilder(AuthRequestPacket.class, FIRST_ID, NetworkDirection.PLAY_TO_SERVER)
                .encoder(AuthRequestPacket::encode)
                .decoder(AuthRequestPacket::decode)
                .consumerMainThread((packet, context) -> {
                    ServerPlayer player = context.get().getSender();
                    if (player == null) {
                        packet.wipe();
                        return;
                    }
                    onRequest.accept(player, packet);
                })
                .add();
        Network.CHANNEL.messageBuilder(AuthStatePacket.class, FIRST_ID + 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(AuthStatePacket::encode)
                .decoder(AuthStatePacket::decode)
                // Le double lambda : la classe cliente n'est jamais chargée sur un serveur dédié.
                .consumerMainThread((packet, context) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                        () -> () -> AuthPage.accept(packet.json())))
                .add();
    }
}
