package fr.eriniumgroup.roleplay.mixin.protection;

import com.sk89q.worldguard.protection.flags.Flags;
import fr.eriniumgroup.roleplay.protection.logic.PlayerStateRules;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.OutgoingChatMessage;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Mixin : Forge n'a aucun événement par destinataire d'un message. Seule la discussion des joueurs est filtrée, pas
 * {@code /say} ni {@code /me}, comme dans le plugin.
 */
@Mixin(PlayerList.class)
public abstract class ReceiveChatMixin {

    @Redirect(method = "broadcastChatMessage(Lnet/minecraft/network/chat/PlayerChatMessage;Ljava/util/function/Predicate;"
            + "Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/network/chat/ChatType$Bound;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;sendChatMessage("
                    + "Lnet/minecraft/network/chat/OutgoingChatMessage;ZLnet/minecraft/network/chat/ChatType$Bound;)V"))
    private void erinium$receiveChat(ServerPlayer receiver, OutgoingChatMessage message, boolean filtered,
                                     ChatType.Bound type) {
        boolean chat = type.chatType()
                == receiver.server.registryAccess().registryOrThrow(Registries.CHAT_TYPE).get(ChatType.CHAT);
        if (!chat || !PlayerStateRules.refuses(receiver, Flags.RECEIVE_CHAT)) {
            receiver.sendChatMessage(message, filtered, type);
        }
    }
}
