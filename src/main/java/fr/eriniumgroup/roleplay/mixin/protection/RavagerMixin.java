package fr.eriniumgroup.roleplay.mixin.protection;

import com.sk89q.worldguard.protection.flags.Flags;
import fr.eriniumgroup.roleplay.protection.logic.ProtectionGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Ravager;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Aucun événement Forge : les feuilles arrachées par le ravageur ({@code ravager-grief}). */
@Mixin(Ravager.class)
public abstract class RavagerMixin {

    @Redirect(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;destroyBlock(Lnet/minecraft/core/BlockPos;ZLnet/minecraft/world/entity/Entity;)Z"))
    private boolean eriniumRavage(Level level, BlockPos pos, boolean drop, Entity entity) {
        return !(level instanceof ServerLevel server && ProtectionGuard.denies(server, pos, Flags.RAVAGER_RAVAGE))
                && level.destroyBlock(pos, drop, entity);
    }
}
