package fr.eriniumgroup.roleplay.mixin.protection;

import com.sk89q.worldguard.protection.flags.Flags;
import fr.eriniumgroup.roleplay.protection.logic.PassiveRules;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BigDripleafBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** La grande feuille qui bascule sous un pied ou un projectile ({@code use-dripleaf}), sans événement Forge. */
@Mixin(BigDripleafBlock.class)
public abstract class BigDripleafMixin {

    @Inject(method = "entityInside", at = @At("HEAD"), cancellable = true)
    private void eriniumStep(BlockState state, Level level, BlockPos pos, Entity entity, CallbackInfo ci) {
        if (level instanceof ServerLevel server && PassiveRules.refusesPress(server, pos, entity, Flags.USE_DRIPLEAF)) {
            ci.cancel();
        }
    }

    @Inject(method = "onProjectileHit", at = @At("HEAD"), cancellable = true)
    private void eriniumShot(Level level, BlockState state, BlockHitResult hit, Projectile projectile, CallbackInfo ci) {
        if (level instanceof ServerLevel server
                && PassiveRules.refusesPress(server, hit.getBlockPos(), projectile, Flags.USE_DRIPLEAF)) {
            ci.cancel();
        }
    }
}
