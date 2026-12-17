package fr.eriniumgroup.roleplay.mixin.auth;

import fr.eriniumgroup.roleplay.auth.AuthFeature;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.OutgoingChatMessage;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Mixin : une session gelée ne lit pas la discussion (messages privés compris). Forge n'a aucun événement par
 * destinataire, et retenir le paquet sur le réseau dérèglerait la discussion signée : le serveur aurait noté un message
 * que le client n'a jamais vu et couperait la connexion à la réponse suivante. On l'arrête donc avant l'envoi, là où
 * passent la discussion, {@code /msg}, {@code /say}, {@code /me} et {@code /teammsg}.
 */
@Mixin(ServerPlayer.class)
public abstract class FrozenChatMixin {

    @Inject(method = "sendChatMessage", at = @At("HEAD"), cancellable = true)
    private void erinium$frozenReadsNothing(OutgoingChatMessage message, boolean filtered, ChatType.Bound type,
                                            CallbackInfo ci) {
        if (AuthFeature.frozen((ServerPlayer) (Object) this)) {
            ci.cancel();
        }
    }
}
