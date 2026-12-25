package fr.eriniumgroup.roleplay.dev.gametest;

import io.netty.channel.Channel;
import io.netty.channel.EventLoop;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.login.ServerboundHelloPacket;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * La connexion continue de lire après un changement d'état du protocole, faute de quoi un joueur reste figé sur
 * « Connexion au serveur… » (voir {@code ConnectionReadMixin}). Une vraie {@link Connection} sur un vrai canal Netty,
 * et une socket locale qui joue le serveur : si le client lit encore, il remarque qu'elle se ferme.
 */
@GameTestHolder("erinium_roleplay")
@PrefixGameTestTemplate(false)
public final class ConnectionGameTests {

    private static final String TEMPLATE = "vide";
    private static final String BATCH = "connection";

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void keepsReadingAfterAProtocolSwitch(GameTestHelper helper) {
        check(helper, false);
    }

    /** Le croisement d'une vraie connexion lente : la remise en lecture précédente n'a pas encore été faite. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void keepsReadingWhenASwitchCrossesAPendingOne(GameTestHelper helper) {
        check(helper, true);
    }

    private static void check(GameTestHelper helper, boolean pending) {
        boolean read;
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            Connection client = new Connection(PacketFlow.CLIENTBOUND);
            Channel channel = Connection.connect(
                    new InetSocketAddress(server.getInetAddress(), server.getLocalPort()), false, client)
                    .syncUninterruptibly().channel();
            try (Socket peer = server.accept()) {
                // La connexion aboutit avant que channelActive n'ait tourné sur le fil réseau.
                waitUntil(() -> client.channel() != null && channel.attr(Connection.ATTRIBUTE_PROTOCOL).get() != null);
                EventLoop loop = channel.eventLoop();
                settle(loop);
                CountDownLatch release = new CountDownLatch(1);
                if (pending) {
                    loop.execute(() -> await(release));
                    // Ce que channelActive laisse en attente quand le fil de connexion va plus vite que le fil réseau.
                    client.setProtocol(ConnectionProtocol.HANDSHAKING);
                }
                // Comme le fil « Server Connector » : un paquet de l'état suivant, envoyé hors du fil réseau.
                client.send(new ServerboundHelloPacket("Essai", Optional.empty()));
                release.countDown();
                settle(loop);
                peer.shutdownOutput();
                read = waitUntil(() -> !client.isConnected());
            } finally {
                channel.close().syncUninterruptibly();
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        helper.assertTrue(read, "le client ne lit plus après le changement d'état : il resterait figé à la connexion");
        helper.succeed();
    }

    /** Laisse passer ce qui est en file sur le fil réseau, et ce que cela y remet. */
    private static void settle(EventLoop loop) {
        for (int i = 0; i < 3; i++) {
            loop.submit(() -> {
            }).syncUninterruptibly();
        }
    }

    private static boolean waitUntil(BooleanSupplier condition) {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > end) {
                return false;
            }
            Thread.onSpinWait();
        }
        return true;
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
