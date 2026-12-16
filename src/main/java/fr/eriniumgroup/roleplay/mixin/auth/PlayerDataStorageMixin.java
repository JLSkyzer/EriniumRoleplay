package fr.eriniumgroup.roleplay.mixin.auth;

import fr.eriniumgroup.roleplay.auth.AuthFeature;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.PlayerDataStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Mixin : en mode hors ligne, une session non connectée porte le pseudo (donc l'identifiant) d'un vrai joueur, dont elle a
 * relu les données. Aucun événement ne permet d'annuler l'écriture d'un joueur ; or une sauvegarde automatique, ou la
 * déconnexion du squatteur, réécrirait ces données par-dessus celles du propriétaire. Une session gelée n'est donc
 * jamais sauvegardée.
 */
@Mixin(PlayerDataStorage.class)
public abstract class PlayerDataStorageMixin {

    @Inject(method = "save", at = @At("HEAD"), cancellable = true)
    private void erinium$skipFrozen(Player player, CallbackInfo ci) {
        if (player instanceof ServerPlayer serverPlayer && AuthFeature.frozen(serverPlayer)) {
            ci.cancel();
        }
    }
}
