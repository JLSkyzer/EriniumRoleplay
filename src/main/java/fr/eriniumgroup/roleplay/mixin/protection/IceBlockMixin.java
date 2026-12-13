package fr.eriniumgroup.roleplay.mixin.protection;

import com.sk89q.worldguard.protection.flags.Flags;
import fr.eriniumgroup.roleplay.protection.logic.ProtectionGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IceBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Aucun événement Forge : la fonte de la glace ({@code ice-melt}) et de la glace givrée ({@code frosted-ice-melt}). */
@Mixin(IceBlock.class)
public abstract class IceBlockMixin {

    @Inject(method = "melt", at = @At("HEAD"), cancellable = true)
    private void eriniumIceMelt(BlockState state, Level level, BlockPos pos, CallbackInfo ci) {
        if (level instanceof ServerLevel server && ProtectionGuard.denies(server, pos,
                state.is(Blocks.FROSTED_ICE) ? Flags.FROSTED_ICE_MELT : Flags.ICE_MELT)) {
            ci.cancel();
        }
    }
}
