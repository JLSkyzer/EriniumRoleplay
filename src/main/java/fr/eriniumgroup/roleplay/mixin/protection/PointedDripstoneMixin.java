package fr.eriniumgroup.roleplay.mixin.protection;

import com.sk89q.worldguard.protection.flags.Flags;
import fr.eriniumgroup.roleplay.protection.logic.ProtectionGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Aucun événement Forge : les stalactites et stalagmites qui s'allongent ({@code rock-growth}). */
@Mixin(PointedDripstoneBlock.class)
public abstract class PointedDripstoneMixin {

    @Inject(method = "grow", at = @At("HEAD"), cancellable = true)
    private static void eriniumRockGrowth(ServerLevel level, BlockPos pos, Direction direction, CallbackInfo ci) {
        if (ProtectionGuard.denies(level, pos.relative(direction), Flags.ROCK_GROWTH)) {
            ci.cancel();
        }
    }
}
