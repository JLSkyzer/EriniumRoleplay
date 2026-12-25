package fr.eriniumgroup.roleplay.mixin.network;

import io.netty.channel.Channel;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Corrige un défaut de Minecraft 1.20.1 qui fige un joueur sur « Connexion au serveur… ». Aucun événement Forge (47.4)
 * ne touche à la lecture réseau, d'où le mixin.
 *
 * <p>Pour changer d'état, {@code Connection} coupe la lecture automatique depuis le fil qui envoie, puis la rétablit
 * depuis le fil réseau dans {@code setProtocol}. Si une remise en lecture précédente est encore en file à ce moment-là
 * (la première connexion d'un jeu lent à démarrer), elle passe entre la coupure demandée et son exécution : la coupure
 * retire alors l'intérêt de lecture alors que la lecture automatique est marquée active, et le rétablissement suivant,
 * qui la croit active, ne redemande rien. Plus rien n'est jamais lu.
 *
 * <p>Ici, chaque changement d'état redemande la lecture, après le rétablissement du jeu. La demander alors qu'elle
 * l'est déjà est sans effet.
 */
@Mixin(Connection.class)
public abstract class ConnectionReadMixin {

    @Shadow
    private Channel channel;

    @Inject(method = "setProtocol", at = @At("TAIL"))
    private void erinium$keepReading(ConnectionProtocol protocol, CallbackInfo callback) {
        Channel current = channel;
        current.eventLoop().execute(() -> {
            if (current.config().isAutoRead()) {
                current.read();
            }
        });
    }
}
