package fr.eriniumgroup.roleplay.mixin.auth;

import com.mojang.authlib.GameProfile;
import fr.eriniumgroup.roleplay.auth.AuthConfig;
import fr.eriniumgroup.roleplay.auth.AuthFeature;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.net.SocketAddress;

/**
 * Mixin : deux moments de la connexion n'annoncent rien à Forge.
 *
 * <ul>
 *   <li>{@code canPlayerLogin} : seul point où l'on peut refuser un pseudo <em>avant</em> que vanilla ne renvoie le joueur
 *       déjà en place sous le même identifiant (l'étape suivante, {@code getPlayerForLogin}). Sans ce refus, quiconque
 *       se connecte sous le pseudo d'un joueur connecté le déconnecterait, en mode hors ligne.</li>
 *   <li>{@code placeNewPlayer} : le premier instant où le joueur existe avec sa connexion et avant qu'il ne reçoive quoi
 *       que ce soit ; {@code PlayerLoggedInEvent} arrive trop tard (le joueur a déjà reçu le monde, et ses données
 *       sauvegardées ont été relues).</li>
 * </ul>
 */
@Mixin(PlayerList.class)
public abstract class PlayerListAuthMixin {

    @Inject(method = "canPlayerLogin", at = @At("HEAD"), cancellable = true)
    private void erinium$refuse(SocketAddress address, GameProfile profile, CallbackInfoReturnable<Component> cir) {
        PlayerList self = (PlayerList) (Object) this;
        if (AuthConfig.active(self.getServer())) {
            AuthFeature.refusal(self.getServer(), profile).ifPresent(cir::setReturnValue);
        }
    }

    @Inject(method = "placeNewPlayer", at = @At("HEAD"))
    private void erinium$begin(Connection connection, ServerPlayer player, CallbackInfo ci) {
        if (AuthConfig.active(player.server)) {
            AuthFeature.begin(connection, player);
        }
    }
}
