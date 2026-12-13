package fr.eriniumgroup.roleplay.mixin.protection;

import fr.eriniumgroup.roleplay.protection.logic.FlowFireRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Forge n'annonce pas l'écoulement d'un liquide : la question « peut-il aller là ? » est posée ici aussi. */
@Mixin(FlowingFluid.class)
public abstract class FlowingFluidMixin {

    // Au retour : la plupart des cases sont déjà refusées par vanilla, sans interroger les régions.
    @Inject(method = "canSpreadTo", at = @At("RETURN"), cancellable = true)
    private void eriniumFlow(BlockGetter level, BlockPos from, BlockState fromState, Direction direction, BlockPos to,
                             BlockState toState, FluidState toFluid, Fluid fluid, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && level instanceof ServerLevel server
                && FlowFireRules.refusesFlow(server, from, fromState, to, toFluid, fluid)) {
            cir.setReturnValue(false);
        }
    }
}
