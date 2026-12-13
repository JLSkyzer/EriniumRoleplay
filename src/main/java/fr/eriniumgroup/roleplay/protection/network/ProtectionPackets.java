package fr.eriniumgroup.roleplay.protection.network;

import fr.eriniumgroup.roleplay.core.network.Network;
import fr.eriniumgroup.roleplay.protection.client.ClientRegionView;
import fr.eriniumgroup.roleplay.protection.event.RegionViewHandler;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;

/** Les paquets de la protection : identifiants 0 à 19 du canal du mod. */
public final class ProtectionPackets {

    private ProtectionPackets() {
    }

    public static void register() {
        Network.CHANNEL.messageBuilder(ShowRegionsPacket.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ShowRegionsPacket::encode)
                .decoder(ShowRegionsPacket::decode)
                .consumerMainThread((packet, context) -> {
                    ServerPlayer player = context.get().getSender();
                    if (player != null) {
                        RegionViewHandler.setShown(player, packet.show());
                    }
                })
                .add();
        Network.CHANNEL.messageBuilder(RegionViewPacket.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(RegionViewPacket::encode)
                .decoder(RegionViewPacket::decode)
                // Le double lambda : la classe cliente n'est jamais chargée sur un serveur dédié.
                .consumerMainThread((packet, context) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                        () -> () -> ClientRegionView.accept(packet)))
                .add();
    }
}
