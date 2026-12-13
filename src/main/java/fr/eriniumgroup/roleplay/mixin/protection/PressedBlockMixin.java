package fr.eriniumgroup.roleplay.mixin.protection;

import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import com.sk89q.worldguard.protection.flags.Flags;
import fr.eriniumgroup.roleplay.protection.logic.PassiveRules;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.TripWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Forge n'annonce pas qu'une entité presse une plaque, un fil ou un bouton ({@code use}). */
@Mixin({BasePressurePlateBlock.class, TripWireBlock.class, ButtonBlock.class})
public abstract class PressedBlockMixin {

    @Inject(method = "entityInside", at = @At("HEAD"), cancellable = true)
    private void eriniumPress(BlockState state, Level level, BlockPos pos, Entity entity, CallbackInfo ci) {
        // Déjà enfoncé : vanilla ne fera rien, inutile d'interroger les régions à chaque tick et pour chaque entité.
        if (state.getOptionalValue(BlockStateProperties.POWERED).orElse(false)
                || state.getOptionalValue(BlockStateProperties.POWER).orElse(0) > 0) {
            return;
        }
        if (level instanceof ServerLevel server && PassiveRules.refusesPress(server, pos, entity, Flags.USE)) {
            ci.cancel();
        }
    }
}
