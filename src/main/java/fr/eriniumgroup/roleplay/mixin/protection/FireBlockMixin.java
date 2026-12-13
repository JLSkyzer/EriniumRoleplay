package fr.eriniumgroup.roleplay.mixin.protection;

import fr.eriniumgroup.roleplay.protection.logic.FlowFireRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Aucun événement Forge : le feu qui consume un bloc et celui qui s'allume plus loin ({@code fire-spread} et les règles de
 * construction). {@code tryCatchFire} et {@code onCaughtFire} viennent de Forge : ils ne sont pas renommés.
 */
@Mixin(FireBlock.class)
public abstract class FireBlockMixin {

    @Inject(method = "tryCatchFire", remap = false, cancellable = true, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;onCaughtFire(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Lnet/minecraft/world/entity/LivingEntity;)V",
            remap = false))
    private void eriniumBurn(Level level, BlockPos pos, int chance, RandomSource random, int age, Direction face,
                             CallbackInfo ci) {
        if (level instanceof ServerLevel server && FlowFireRules.refusesBurn(server, pos.relative(face), pos)) {
            ci.cancel();
        }
    }

    /** Le second {@code setBlock} seulement : le premier fait vieillir le feu. */
    @Redirect(method = "tick", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/server/level/ServerLevel;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"))
    private boolean eriniumFireSpread(ServerLevel level, BlockPos target, BlockState state, int update,
                                      BlockState fireState, ServerLevel fireLevel, BlockPos fire, RandomSource random) {
        return !FlowFireRules.refusesFireSpread(level, fire, target) && level.setBlock(target, state, update);
    }
}
