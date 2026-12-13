package fr.eriniumgroup.roleplay.mixin.protection;

import com.sk89q.worldguard.protection.flags.Flags;
import fr.eriniumgroup.roleplay.protection.logic.ProtectionGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SpreadingSnowyDirtBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Aucun événement Forge : l'herbe ({@code grass-growth}) et le mycélium ({@code mycelium-spread}) qui gagnent la terre.
 * Le second appel seulement : le premier rend le bloc à la terre.
 */
@Mixin(SpreadingSnowyDirtBlock.class)
public abstract class SpreadingDirtMixin {

    @Redirect(method = "randomTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z", ordinal = 1))
    private boolean eriniumSpread(ServerLevel level, BlockPos pos, BlockState state) {
        return !ProtectionGuard.denies(level, pos, state.is(Blocks.MYCELIUM) ? Flags.MYCELIUM_SPREAD : Flags.GRASS_SPREAD)
                && level.setBlockAndUpdate(pos, state);
    }
}
