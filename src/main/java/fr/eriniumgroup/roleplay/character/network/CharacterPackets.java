package fr.eriniumgroup.roleplay.character.network;

import fr.eriniumgroup.roleplay.character.client.CharacterClient;
import fr.eriniumgroup.roleplay.core.network.Network;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;

import java.util.function.BiConsumer;

/**
 * Les paquets des personnages : identifiants 30 à 33, dans la plage 30 à 39 réservée par {@code ARCHITECTURE.md}.
 * {@code DistExecutor} en double lambda : la classe cliente n'est jamais chargée sur un serveur dédié.
 */
public final class CharacterPackets {

    public static final int FIRST_ID = 30;

    private CharacterPackets() {
    }

    public static void register(BiConsumer<ServerPlayer, String> onRequest) {
        Network.CHANNEL.messageBuilder(CharacterRequestPacket.class, FIRST_ID, NetworkDirection.PLAY_TO_SERVER)
                .encoder(CharacterRequestPacket::encode)
                .decoder(CharacterRequestPacket::decode)
                .consumerMainThread((packet, context) -> {
                    ServerPlayer player = context.get().getSender();
                    if (player != null) {
                        onRequest.accept(player, packet.json());
                    }
                })
                .add();
        Network.CHANNEL.messageBuilder(CharacterStatePacket.class, FIRST_ID + 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(CharacterStatePacket::encode)
                .decoder(CharacterStatePacket::decode)
                .consumerMainThread((packet, context) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                        () -> () -> CharacterClient.state(packet.json())))
                .add();
        Network.CHANNEL.messageBuilder(AppearancePacket.class, FIRST_ID + 2, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(AppearancePacket::encode)
                .decoder(AppearancePacket::decode)
                .consumerMainThread((packet, context) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                        () -> () -> CharacterClient.appearance(packet.player(), packet.json())))
                .add();
        Network.CHANNEL.messageBuilder(CardPacket.class, FIRST_ID + 3, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(CardPacket::encode)
                .decoder(CardPacket::decode)
                .consumerMainThread((packet, context) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                        () -> () -> CharacterClient.card(packet.json())))
                .add();
    }
}
