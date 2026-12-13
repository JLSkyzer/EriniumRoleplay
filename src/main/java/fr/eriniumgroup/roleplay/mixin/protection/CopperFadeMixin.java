package fr.eriniumgroup.roleplay.mixin.protection;

import com.sk89q.worldguard.protection.flags.Flags;
import fr.eriniumgroup.roleplay.protection.logic.ProtectionGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.WeatheringCopperFullBlock;
import net.minecraft.world.level.block.WeatheringCopperSlabBlock;
import net.minecraft.world.level.block.WeatheringCopperStairBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Aucun événement Forge : l'oxydation du cuivre ({@code copper-fade}). */
@Mixin({WeatheringCopperFullBlock.class, WeatheringCopperSlabBlock.class, WeatheringCopperStairBlock.class})
public abstract class CopperFadeMixin {

    @Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
    private void eriniumCopperFade(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        if (ProtectionGuard.denies(level, pos, Flags.COPPER_FADE)) {
            ci.cancel();
        }
    }
}
