package fr.eriniumgroup.roleplay.mixin.protection;

import com.sk89q.worldguard.protection.flags.Flags;
import fr.eriniumgroup.roleplay.protection.logic.ProtectionGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.SculkSpreader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Aucun événement Forge : la charge de sculk qui avance et pose ses veines ({@code sculk-growth}). */
@Mixin(SculkSpreader.ChargeCursor.class)
public abstract class SculkCursorMixin {

    @Shadow
    private BlockPos pos;

    @Inject(method = "update", at = @At("HEAD"), cancellable = true)
    private void eriniumSculkCursor(LevelAccessor level, BlockPos origin, RandomSource random, SculkSpreader spreader,
                                    boolean convert, CallbackInfo ci) {
        if (level instanceof ServerLevel server && ProtectionGuard.denies(server, pos, Flags.SCULK_GROWTH)) {
            ci.cancel();
        }
    }
}
