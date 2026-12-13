package fr.eriniumgroup.roleplay.mixin.protection;

import com.sk89q.worldguard.protection.flags.Flags;
import fr.eriniumgroup.roleplay.protection.logic.ProtectionGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.SculkSpreader;
import net.minecraft.world.level.block.SculkVeinBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Aucun événement Forge : le sculk qui remplace un bloc ({@code sculk-growth}). La génération du monde n'est pas jugée. */
@Mixin(SculkVeinBlock.class)
public abstract class SculkVeinMixin {

    @Inject(method = "attemptPlaceSculk", at = @At("HEAD"), cancellable = true)
    private void eriniumSculkPlace(SculkSpreader spreader, LevelAccessor level, BlockPos pos, RandomSource random,
                                   CallbackInfoReturnable<Boolean> cir) {
        if (level instanceof ServerLevel server && ProtectionGuard.denies(server, pos, Flags.SCULK_GROWTH)) {
            cir.setReturnValue(false);
        }
    }
}
