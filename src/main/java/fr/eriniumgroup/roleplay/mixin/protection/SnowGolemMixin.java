package fr.eriniumgroup.roleplay.mixin.protection;

import com.sk89q.worldguard.protection.flags.Flags;
import fr.eriniumgroup.roleplay.protection.logic.ProtectionGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Aucun événement Forge : la traînée du bonhomme de neige ({@code snowman-trails}). */
@Mixin(SnowGolem.class)
public abstract class SnowGolemMixin {

    @Redirect(method = "aiStep", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private boolean eriniumSnowTrail(Level level, BlockPos pos, BlockState state) {
        return !(level instanceof ServerLevel server && ProtectionGuard.denies(server, pos, Flags.SNOWMAN_TRAILS))
                && level.setBlockAndUpdate(pos, state);
    }
}
