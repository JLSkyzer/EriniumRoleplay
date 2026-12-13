package fr.eriniumgroup.roleplay.mixin.protection;

import com.sk89q.worldguard.protection.flags.Flags;
import fr.eriniumgroup.roleplay.protection.logic.ProtectionGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Aucun événement Forge : la chute des feuilles ({@code leaf-decay}). */
@Mixin(LeavesBlock.class)
public abstract class LeavesBlockMixin {

    @Shadow
    protected abstract boolean decaying(BlockState state);

    @Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
    private void eriniumLeafDecay(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        if (decaying(state) && ProtectionGuard.denies(level, pos, Flags.LEAF_DECAY)) {
            ci.cancel();
        }
    }
}
