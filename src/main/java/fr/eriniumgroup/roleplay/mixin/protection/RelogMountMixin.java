package fr.eriniumgroup.roleplay.mixin.protection;

import fr.eriniumgroup.roleplay.protection.event.EntityProtectionHandler;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Mixin : à la connexion, vanilla remet le joueur sur sa monture sauvegardée et <b>détruit la monture</b> si c'est refusé.
 * Forge n'annonce pas que ce montage-là est un retour ; la protection ne doit pas le juger.
 */
@Mixin(PlayerList.class)
public abstract class RelogMountMixin {

    @Redirect(method = "placeNewPlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;startRiding(Lnet/minecraft/world/entity/Entity;Z)Z"))
    private boolean erinium$remount(ServerPlayer player, Entity mount, boolean force) {
        EntityProtectionHandler.beginRemount();
        try {
            return player.startRiding(mount, force);
        } finally {
            EntityProtectionHandler.endRemount();
        }
    }
}
