package fr.eriniumgroup.roleplay.mixin.protection;

import com.sk89q.worldguard.protection.flags.Flags;
import fr.eriniumgroup.roleplay.protection.logic.ProtectionGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Aucun événement Forge : la neige qui tombe ({@code snow-fall}) et l'eau qui gèle ({@code ice-form}). */
@Mixin(ServerLevel.class)
public abstract class WeatherMixin {

    @Redirect(method = "tickChunk", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/biome/Biome;shouldFreeze(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)Z"))
    private boolean eriniumIceForm(Biome biome, LevelReader level, BlockPos pos) {
        return biome.shouldFreeze(level, pos)
                && !ProtectionGuard.denies((ServerLevel) (Object) this, pos, Flags.ICE_FORM);
    }

    @Redirect(method = "tickChunk", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/biome/Biome;shouldSnow(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)Z"))
    private boolean eriniumSnowFall(Biome biome, LevelReader level, BlockPos pos) {
        return biome.shouldSnow(level, pos)
                && !ProtectionGuard.denies((ServerLevel) (Object) this, pos, Flags.SNOW_FALL);
    }
}
