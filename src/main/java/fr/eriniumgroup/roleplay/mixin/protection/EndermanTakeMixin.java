package fr.eriniumgroup.roleplay.mixin.protection;

import com.sk89q.worldguard.protection.flags.Flags;
import fr.eriniumgroup.roleplay.protection.logic.ProtectionGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.monster.EnderMan;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Aucun événement Forge : l'enderman qui prend un bloc ({@code enderman-grief}). Le test de visée est rendu faux ; couper
 * le retrait du bloc lui en donnerait une copie.
 */
@Mixin(targets = "net.minecraft.world.entity.monster.EnderMan$EndermanTakeBlockGoal")
public abstract class EndermanTakeMixin {

    @Shadow
    @Final
    private EnderMan enderman;

    @Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/BlockPos;equals(Ljava/lang/Object;)Z",
            remap = false))
    private boolean eriniumTake(BlockPos hit, Object wanted) {
        return hit.equals(wanted) && !(enderman.level() instanceof ServerLevel server
                && ProtectionGuard.denies(server, (BlockPos) wanted, Flags.ENDER_BUILD));
    }
}
