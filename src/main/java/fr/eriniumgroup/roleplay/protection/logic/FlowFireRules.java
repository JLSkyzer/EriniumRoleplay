package fr.eriniumgroup.roleplay.protection.logic;

import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.config.WorldConfiguration;
import com.sk89q.worldguard.protection.flags.Flags;
import fr.eriniumgroup.roleplay.protection.ProtectionFeature;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeWorlds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

/** Ce que les mixins du feu et des écoulements demandent. */
public final class FlowFireRules {

    private FlowFireRules() {
    }

    /**
     * Un bloc que le feu s'apprête à consumer. Comme le plugin : {@code fire-spread deny} éteint les feux autour de lui, et
     * le feu venu d'une zone sans droit sur ce bloc s'éteint.
     */
    public static boolean refusesBurn(ServerLevel level, BlockPos fire, BlockPos target) {
        if (ProtectionGuard.denies(level, target, Flags.FIRE_SPREAD)) {
            for (Direction side : Direction.values()) {
                extinguish(level, target.relative(side));
            }
            return true;
        }
        if (!ProtectionGuard.allowsFrom(level, fire, target, Flags.BLOCK_BREAK)) {
            extinguish(level, fire);
            return true;
        }
        return false;
    }

    /**
     * Un feu qui s'allume plus loin. {@code fire-spread} est permis par défaut et vaut donc autorisation, comme dans le
     * plugin : seul un refus arrête l'apparition des flammes.
     */
    public static boolean refusesFireSpread(ServerLevel level, BlockPos fire, BlockPos target) {
        return !ProtectionGuard.allowsFrom(level, fire, target, Flags.BLOCK_PLACE, Flags.LIGHTER, Flags.FIRE_SPREAD);
    }

    /**
     * Un liquide qui passe d'une case à l'autre : {@code water-flow} et {@code lava-flow} jugés à la case de départ, et
     * l'entrée dans une zone jugée comme une construction faite depuis cette case.
     */
    public static boolean refusesFlow(ServerLevel level, BlockPos from, BlockState fromState, BlockPos to, FluidState target,
                                      Fluid fluid) {
        if (!ProtectionFeature.isRunning()) {
            return false;
        }
        WorldConfiguration config = WorldGuard.getInstance().getPlatform().getGlobalStateManager()
                .get(ForgeWorlds.world(level));
        if (!config.useRegions) {
            return false;
        }
        if (config.highFreqFlags
                && (fluid.is(FluidTags.WATER) && ProtectionGuard.denies(level, from, Flags.WATER_FLOW)
                || fluid.is(FluidTags.LAVA) && ProtectionGuard.denies(level, from, Flags.LAVA_FLOW))) {
            return true;
        }
        return config.checkLiquidFlow && !target.getType().isSame(fluid)
                && !ProtectionGuard.allowsFrom(level, from, to, Flags.BLOCK_PLACE);
    }

    private static void extinguish(ServerLevel level, BlockPos pos) {
        if (level.getBlockState(pos).getBlock() instanceof BaseFireBlock) {
            level.removeBlock(pos, false);
        }
    }
}
