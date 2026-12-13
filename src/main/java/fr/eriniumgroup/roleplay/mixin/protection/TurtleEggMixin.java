package fr.eriniumgroup.roleplay.mixin.protection;

import fr.eriniumgroup.roleplay.protection.logic.PassiveRules;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.TurtleEggBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Un œuf écrasé en marchant ou en tombant dessus, sans événement Forge ({@code block-trampling}). */
@Mixin(TurtleEggBlock.class)
public abstract class TurtleEggMixin {

    @Inject(method = "destroyEgg", at = @At("HEAD"), cancellable = true)
    private void eriniumCrush(Level level, BlockState state, BlockPos pos, Entity entity, int chance, CallbackInfo ci) {
        if (level instanceof ServerLevel server && PassiveRules.refusesEggBreak(server, pos, entity)) {
            ci.cancel();
        }
    }
}
