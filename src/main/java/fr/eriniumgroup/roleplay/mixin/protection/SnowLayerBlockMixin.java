package fr.eriniumgroup.roleplay.mixin.protection;

import com.sk89q.worldguard.protection.flags.Flags;
import fr.eriniumgroup.roleplay.protection.logic.ProtectionGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Aucun événement Forge : la fonte de la neige ({@code snow-melt}). */
@Mixin(SnowLayerBlock.class)
public abstract class SnowLayerBlockMixin {

    // Juste avant que la neige fonde : la plupart des ticks aléatoires ne font rien et n'interrogent pas les régions.
    @Inject(method = "randomTick", cancellable = true, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/SnowLayerBlock;dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V"))
    private void eriniumSnowLayerBlock(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        if (ProtectionGuard.denies(level, pos, Flags.SNOW_MELT)) {
            ci.cancel();
        }
    }
}
