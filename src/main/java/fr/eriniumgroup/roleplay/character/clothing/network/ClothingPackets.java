package fr.eriniumgroup.roleplay.character.clothing.network;

import fr.eriniumgroup.roleplay.character.clothing.Worn;
import fr.eriniumgroup.roleplay.character.clothing.client.ClothingStore;
import fr.eriniumgroup.roleplay.character.clothing.logic.WearRules;
import fr.eriniumgroup.roleplay.core.network.Network;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.PacketDistributor;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Les paquets des vêtements : 40 (demande d'ouverture), 41 (tenue d'un joueur), 42 (refus), dans la plage 40 à 49
 * réservée par {@code ARCHITECTURE.md}. {@code DistExecutor} en double lambda : la classe cliente n'est jamais chargée
 * sur un serveur dédié.
 */
public final class ClothingPackets {

    public static final int FIRST_ID = 40;

    private ClothingPackets() {
    }

    public static void register(Consumer<ServerPlayer> onOpen) {
        Network.CHANNEL.messageBuilder(ClothingOpenPacket.class, FIRST_ID, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ClothingOpenPacket::encode)
                .decoder(ClothingOpenPacket::decode)
                .consumerMainThread((packet, context) -> {
                    ServerPlayer player = context.get().getSender();
                    if (player != null) {
                        onOpen.accept(player);
                    }
                })
                .add();
        Network.CHANNEL.messageBuilder(OutfitPacket.class, FIRST_ID + 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(OutfitPacket::encode)
                .decoder(OutfitPacket::decode)
                .consumerMainThread((packet, context) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                        () -> () -> ClothingStore.put(packet.player(), packet.outfit())))
                .add();
        Network.CHANNEL.messageBuilder(RefusalPacket.class, FIRST_ID + 2, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(RefusalPacket::encode)
                .decoder(RefusalPacket::decode)
                .consumerMainThread((packet, context) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                        () -> () -> ClothingStore.refused(packet.key(), packet.argumentKey())))
                .add();
    }

    /** Côté client : demande au serveur d'ouvrir la garde-robe. */
    public static void requestOpen() {
        Network.CHANNEL.sendToServer(new ClothingOpenPacket());
    }

    public static void outfit(PacketDistributor.PacketTarget target, UUID player, List<Worn> outfit) {
        Network.CHANNEL.send(target, new OutfitPacket(player, outfit));
    }

    public static void refuse(ServerPlayer player, WearRules.Refusal refusal) {
        refuse(player, refusal.key(), refusal.blocker() == null ? "" : refusal.blocker().nameKey());
    }

    /** {@code argumentKey} : la clé mise à la place de {@code %s} dans le texte du refus, vide s'il n'y en a pas. */
    public static void refuse(ServerPlayer player, String key, String argumentKey) {
        Network.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new RefusalPacket(key, argumentKey));
    }
}
