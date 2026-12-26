package fr.eriniumgroup.roleplay.dev.gametest;

import com.mojang.authlib.GameProfile;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import javax.annotation.Nullable;
import java.net.SocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Un vrai {@link ServerPlayer}, inscrit dans la liste du serveur avec une connexion en mémoire : les événements de
 * connexion partent, le serveur le voit à chaque tick et ce qu'on lui envoie se relit. {@link #close()} le déconnecte.
 */
final class SimulatedPlayer extends ServerPlayer implements AutoCloseable {

    private final int permissionLevel;
    private final List<Object> packets = new ArrayList<>();
    private EmbeddedChannel channel;
    private final SerialWrites writes = new SerialWrites();
    private boolean closed;
    /** Le joueur que la liste connaît : la réapparition en crée un autre sur la même connexion. */
    private ServerPlayer current = this;

    private SimulatedPlayer(ServerLevel level, GameProfile profile, int permissionLevel) {
        super(level.getServer(), level, profile);
        this.permissionLevel = permissionLevel;
    }

    /** Connecte un joueur sans aucun droit à cet endroit de la structure. */
    static SimulatedPlayer join(GameTestHelper helper, String name, BlockPos relative) {
        return join(helper, name, relative, 0);
    }

    static SimulatedPlayer join(GameTestHelper helper, String name, BlockPos relative, int permissionLevel) {
        // Un identifiant neuf à chaque fois : ni sauvegarde ni session ne restent d'un essai à l'autre.
        return connect(helper, new GameProfile(UUID.randomUUID(), name), relative, permissionLevel, null);
    }

    /** Reconnecte un joueur déjà venu : sa sauvegarde est relue, position et monture comprises. */
    static SimulatedPlayer rejoin(GameTestHelper helper, GameProfile profile, BlockPos relative) {
        return connect(helper, profile, relative, 0, null);
    }

    /** Comme {@link #rejoin}, mais la connexion annonce cette adresse dès l'arrivée. */
    static SimulatedPlayer rejoin(GameTestHelper helper, GameProfile profile, BlockPos relative, SocketAddress address) {
        return connect(helper, profile, relative, 0, address);
    }

    private static SimulatedPlayer connect(GameTestHelper helper, GameProfile profile, BlockPos relative,
                                           int permissionLevel, @Nullable SocketAddress address) {
        ServerLevel level = helper.getLevel();
        SimulatedPlayer player = new SimulatedPlayer(level, profile, permissionLevel);
        BlockPos pos = helper.absolutePos(relative);
        player.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0.0F, 0.0F);
        Connection connection = address == null ? new Connection(PacketFlow.SERVERBOUND)
                : new Connection(PacketFlow.SERVERBOUND) {
                    @Override
                    public SocketAddress getRemoteAddress() {
                        return address;
                    }
                };
        player.channel = new EmbeddedChannel(connection);
        // Au plus près de la tête : tout ce qui part passe par là, quel que soit le fil.
        player.channel.pipeline().addFirst(player.writes);
        level.getServer().getPlayerList().placeNewPlayer(connection, player);
        return player;
    }

    @Override
    protected int getPermissionLevel() {
        return permissionLevel;
    }

    /** Tous les paquets reçus depuis la connexion, du plus ancien au plus récent. */
    <T> List<T> received(Class<T> type) {
        channel.runPendingTasks();
        synchronized (writes) {
            for (Object packet = channel.readOutbound(); packet != null; packet = channel.readOutbound()) {
                packets.add(packet);
            }
        }
        return packets.stream().filter(type::isInstance).map(type::cast).toList();
    }

    /** Fait réapparaître le joueur comme le ferait l'écran de mort. */
    ServerPlayer reviveAsNewPlayer() {
        current = server.getPlayerList().respawn(current, false);
        current.connection.player = current;
        return current;
    }

    @Override
    public void close() {
        if (!closed) {
            closed = true;
            server.getPlayerList().remove(current);
        }
    }

    /**
     * Un canal en mémoire écrit sur le fil qui l'appelle, sans file d'attente comme un vrai canal : une réponse envoyée
     * par une tâche de fond en même temps que le fil serveur boucle la liste d'envoi de Netty et fige le serveur.
     */
    private static final class SerialWrites extends ChannelOutboundHandlerAdapter {

        @Override
        public synchronized void write(ChannelHandlerContext context, Object message, ChannelPromise promise) {
            context.write(message, promise);
        }

        @Override
        public synchronized void flush(ChannelHandlerContext context) {
            context.flush();
        }
    }
}
