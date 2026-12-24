package fr.eriniumgroup.roleplay.auth.network;

import fr.eriniumgroup.roleplay.auth.AuthSession;
import fr.eriniumgroup.roleplay.core.Reference;
import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.ChannelPromise;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundDisguisedChatPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundChatSessionUpdatePacket;
import net.minecraft.network.protocol.game.ServerboundClientInformationPacket;
import net.minecraft.network.protocol.game.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.game.ServerboundPongPacket;
import net.minecraft.network.protocol.game.ServerboundResourcePackPacket;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Le filtre de paquets d'une session non connectée, posé sur la connexion <em>avant</em> le gestionnaire de paquets du
 * jeu. <strong>Liste blanche</strong> : tant que la session n'est pas authentifiée, tout paquet entrant est jeté sauf
 * le signal de vie, le pong, la confirmation de téléportation, les réglages du client, la session de chat, l'état du
 * paquet de ressources et les paquets d'authentification du mod. Un paquet que le jeu ou un autre mod ajoutera demain
 * est donc jeté par défaut : on n'a pas à penser à le bloquer.
 *
 * <p>Ce filtre travaille en amont de tout événement Forge et de toute permission : un opérateur non connecté est filtré
 * comme n'importe qui. Les événements de {@code core.hold.HoldGuard} ne sont qu'un filet derrière lui.
 *
 * <p>Vers le client, il retient les <strong>messages système et le chat déguisé</strong> : un intrus sous le pseudo
 * d'un autre ne lit rien de ce qui se dit. La discussion signée ({@code ClientboundPlayerChatPacket}) est arrêtée plus
 * tôt, par {@code FrozenChatMixin} : la retenir ici dérèglerait la chaîne de signatures suivie par le serveur.
 */
public final class AuthGate extends ChannelDuplexHandler {

    public static final String NAME = "erinium_auth_gate";

    /** Les seuls types de paquets (hors paquets du mod) qu'une session non connectée peut envoyer. */
    public static final List<Class<? extends Packet<?>>> ALLOWED_TYPES = List.of(
            ServerboundKeepAlivePacket.class,
            ServerboundPongPacket.class,
            ServerboundAcceptTeleportationPacket.class,
            ServerboundClientInformationPacket.class,
            ServerboundChatSessionUpdatePacket.class,
            ServerboundResourcePackPacket.class);

    private final AuthSession session;
    private final AtomicInteger dropped = new AtomicInteger();

    public AuthGate(AuthSession session) {
        this.session = session;
    }

    /** Pose le filtre avant le gestionnaire de paquets ({@code packet_handler}) ; en tête s'il n'y en a pas (canal d'essai). */
    public static void install(Channel channel, AuthSession session) {
        ChannelPipeline pipeline = channel.pipeline();
        AuthGate gate = new AuthGate(session);
        if (pipeline.get("packet_handler") != null) {
            pipeline.addBefore("packet_handler", NAME, gate);
        } else {
            pipeline.addFirst(NAME, gate);
        }
    }

    /** Ce paquet peut-il venir d'une session non connectée ? */
    public static boolean allows(Object packet) {
        if (packet instanceof ServerboundCustomPayloadPacket custom) {
            return isAuthPayload(custom);
        }
        for (Class<? extends Packet<?>> type : ALLOWED_TYPES) {
            if (type.isInstance(packet)) {
                return true;
            }
        }
        return false;
    }

    /** Un paquet du canal du mod dont l'identifiant (premier octet) est dans la plage d'authentification. */
    private static boolean isAuthPayload(ServerboundCustomPayloadPacket packet) {
        if (!Reference.id("main").equals(packet.getIdentifier())) {
            return false;
        }
        FriendlyByteBuf data = packet.getData();
        if (data.readableBytes() < 1) {
            return false;
        }
        ByteBuf peek = data;
        int discriminator = peek.getUnsignedByte(peek.readerIndex());
        return discriminator >= AuthPackets.FIRST_ID && discriminator <= AuthPackets.LAST_ID;
    }

    /** Nombre de paquets jetés par ce filtre. */
    public int dropped() {
        return dropped.get();
    }

    @Override
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
        if (!session.authenticated()
                && (msg instanceof ClientboundSystemChatPacket || msg instanceof ClientboundDisguisedChatPacket)) {
            promise.trySuccess(); // tenu pour envoyé : ce que l'appelant attache à l'envoi se déroule normalement
            return;
        }
        super.write(ctx, msg, promise);
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
        if (session.authenticated() || allows(msg)) {
            ctx.fireChannelRead(msg);
            return;
        }
        // Un paquet jeté ne passe jamais par le gestionnaire qui libère son tampon : on le libère ici, sinon chaque
        // charge personnalisée d'une session non connectée (même celle d'un client honnête) fuirait.
        if (msg instanceof ServerboundCustomPayloadPacket custom) {
            custom.getData().release();
        }
        if (dropped.incrementAndGet() == 1) {
            Reference.LOGGER.debug("Session non connectée de {} : paquets filtrés (premier : {})", session.name(),
                    msg.getClass().getSimpleName());
        }
    }
}
