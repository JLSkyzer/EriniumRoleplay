package fr.eriniumgroup.roleplay.mixin.protection;

import com.sk89q.worldguard.protection.flags.Flags;
import fr.eriniumgroup.roleplay.protection.logic.ProtectionGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Aucun événement Forge : la terre labourée qui s'assèche ou s'humidifie ({@code moisture-change}) et qui redevient terre
 * ({@code soil-dry}).
 */
@Mixin(FarmBlock.class)
public abstract class FarmBlockMixin {

    @Redirect(method = "randomTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"))
    private boolean eriniumMoisture(ServerLevel level, BlockPos pos, BlockState state, int update) {
        return !ProtectionGuard.denies(level, pos, Flags.MOISTURE_CHANGE) && level.setBlock(pos, state, update);
    }

    @Redirect(method = "randomTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/FarmBlock;turnToDirt(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V"))
    private void eriniumSoilDry(Entity entity, BlockState state, Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel server && ProtectionGuard.denies(server, pos, Flags.SOIL_DRY))) {
            FarmBlock.turnToDirt(entity, state, level, pos);
        }
    }
}
