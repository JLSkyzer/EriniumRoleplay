package fr.eriniumgroup.roleplay.mixin.protection;

import fr.eriniumgroup.roleplay.protection.logic.PassiveRules;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.RemoveBlockGoal;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Le zombie qui piétine des œufs les retire sans passer par {@code TurtleEggBlock.destroyEgg}. */
@Mixin(RemoveBlockGoal.class)
public abstract class RemoveBlockGoalMixin {

    @Shadow
    @Final
    private Mob removerMob;

    @Redirect(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;removeBlock(Lnet/minecraft/core/BlockPos;Z)Z"))
    private boolean eriniumRemove(Level level, BlockPos pos, boolean moving) {
        if (level instanceof ServerLevel server && PassiveRules.refusesEggBreak(server, pos, removerMob)) {
            return false;
        }
        return level.removeBlock(pos, moving);
    }
}
