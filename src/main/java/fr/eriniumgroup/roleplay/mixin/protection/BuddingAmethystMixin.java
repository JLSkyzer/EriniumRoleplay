package fr.eriniumgroup.roleplay.mixin.protection;

import com.sk89q.worldguard.protection.flags.Flags;
import fr.eriniumgroup.roleplay.protection.logic.ProtectionGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BuddingAmethystBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Aucun événement Forge : les bourgeons d'améthyste ({@code rock-growth}). */
@Mixin(BuddingAmethystBlock.class)
public abstract class BuddingAmethystMixin {

    @Redirect(method = "randomTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private boolean eriniumBuddingAmethyst(ServerLevel level, BlockPos pos, BlockState state) {
        return !ProtectionGuard.denies(level, pos, Flags.ROCK_GROWTH) && level.setBlockAndUpdate(pos, state);
    }
}
