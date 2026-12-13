package fr.eriniumgroup.roleplay.dev.gametest;

import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import javax.annotation.Nullable;

/** Le feu qui se propage et les liquides qui coulent. La région couvre x = 0 à 2 ; au-delà, c'est le dehors. */
@GameTestHolder("erinium_roleplay")
@PrefixGameTestTemplate(false)
public final class FluidFireGameTests {

    private static final String TEMPLATE = "vide";
    private static final String BATCH = "feu";
    private static final BlockPos MIN = new BlockPos(0, 1, 0);
    private static final BlockPos MAX = new BlockPos(2, 4, 4);

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void fireDoesNotSpreadInDenyRegion(GameTestHelper helper) {
        try (RegionFixture region = region(helper, "firespread", Flags.FIRE_SPREAD)) {
            BlockPos inside = new BlockPos(1, 2, 2);
            BlockPos outside = new BlockPos(4, 2, 2);
            for (BlockPos fire : new BlockPos[] {inside, outside}) {
                for (BlockPos floor : BlockPos.betweenClosed(fire.offset(-1, -1, -1), fire.offset(1, -1, 1))) {
                    helper.setBlock(floor, Blocks.OAK_PLANKS);
                }
                burn(helper, fire, 200);
            }
            helper.assertTrue(spread(helper, outside), "fire-spread : le temoin n'a pas change");
            helper.assertTrue(!spread(helper, inside), "fire-spread : le feu s'est propage dans la region");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void fireOutsideDoesNotBurnRegion(GameTestHelper helper) {
        try (RegionFixture region = region(helper, "fireout", null)) {
            BlockPos fire = new BlockPos(3, 2, 2);
            helper.setBlock(fire.below(), Blocks.STONE);
            helper.setBlock(fire.west(), Blocks.OAK_PLANKS);
            helper.setBlock(fire.east(), Blocks.OAK_PLANKS);
            burn(helper, fire, 300);
            helper.assertTrue(!is(helper, fire.east(), Blocks.OAK_PLANKS), "incendie : le temoin n'a pas brule");
            helper.assertTrue(is(helper, fire.west(), Blocks.OAK_PLANKS), "incendie : la region a brule");
        }
        helper.succeed();
    }

    /** Garde-fou : sans flag, le feu d'une région la brûle comme avant. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void fireInsideRegionStillBurnsIt(GameTestHelper helper) {
        try (RegionFixture region = region(helper, "firein", null)) {
            BlockPos fire = new BlockPos(1, 2, 2);
            helper.setBlock(fire.below(), Blocks.STONE);
            helper.setBlock(fire.west(), Blocks.OAK_PLANKS);
            burn(helper, fire, 300);
            helper.assertTrue(!is(helper, fire.west(), Blocks.OAK_PLANKS), "incendie interne refuse");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void waterFlowDenyStopsWater(GameTestHelper helper) {
        denyFlow(helper, "water", Flags.WATER_FLOW, Blocks.WATER);
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void lavaFlowDenyStopsLava(GameTestHelper helper) {
        denyFlow(helper, "lava", Flags.LAVA_FLOW, Blocks.LAVA);
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void outsideLiquidStopsAtBorder(GameTestHelper helper) {
        try (RegionFixture region = region(helper, "border", null)) {
            channel(helper);
            BlockPos source = new BlockPos(3, 2, 2);
            flow(helper, source, Blocks.WATER);
            helper.assertTrue(is(helper, source.east(), Blocks.WATER), "frontiere : le temoin n'a pas coule");
            helper.assertTrue(helper.getBlockState(source.west()).isAir(), "frontiere : l'eau est entree");
        }
        helper.succeed();
    }

    /** Garde-fou : le liquide d'une région coule en elle-même. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void insideLiquidFlowsInside(GameTestHelper helper) {
        try (RegionFixture region = region(helper, "within", null)) {
            channel(helper);
            BlockPos source = new BlockPos(1, 2, 2);
            flow(helper, source, Blocks.WATER);
            helper.assertTrue(is(helper, source.east(), Blocks.WATER) && is(helper, source.west(), Blocks.WATER),
                    "l'eau de la region ne coule plus en elle");
        }
        helper.succeed();
    }

    private static void denyFlow(GameTestHelper helper, String id, StateFlag flag, Block liquid) {
        try (RegionFixture region = region(helper, id, flag)) {
            channel(helper);
            BlockPos inside = new BlockPos(1, 2, 2);
            BlockPos outside = new BlockPos(4, 2, 2);
            // Une cloison sépare les deux sources.
            helper.setBlock(new BlockPos(3, 2, 2), Blocks.STONE);
            flow(helper, inside, liquid);
            flow(helper, outside, liquid);
            helper.assertTrue(is(helper, outside.east(), liquid), flag.getName() + " : le temoin n'a pas coule");
            helper.assertTrue(helper.getBlockState(inside.east()).isAir() && helper.getBlockState(inside.west()).isAir(),
                    flag.getName() + " : a coule dans la region");
        }
        helper.succeed();
    }

    /** Un couloir de pierre fermé aux deux bouts : le liquide n'a que l'est et l'ouest, sans trou qui l'attire. */
    private static void channel(GameTestHelper helper) {
        for (int x = -1; x <= 6; x++) {
            helper.setBlock(new BlockPos(x, 1, 2), Blocks.STONE);
            helper.setBlock(new BlockPos(x, 2, 1), Blocks.STONE);
            helper.setBlock(new BlockPos(x, 2, 3), Blocks.STONE);
        }
        helper.setBlock(new BlockPos(-1, 2, 2), Blocks.STONE);
        helper.setBlock(new BlockPos(6, 2, 2), Blocks.STONE);
    }

    private static void flow(GameTestHelper helper, BlockPos relative, Block liquid) {
        helper.setBlock(relative, liquid);
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(relative);
        level.getFluidState(pos).tick(level, pos);
    }

    private static RegionFixture region(GameTestHelper helper, String id, @Nullable StateFlag denied) {
        RegionFixture region = RegionFixture.define(helper, id, MIN, MAX);
        if (denied != null) {
            region.region().setFlag(denied, StateFlag.State.DENY);
        }
        return region;
    }

    /** Fait agir un feu à cet endroit, en le rallumant s'il s'éteint. */
    private static void burn(GameTestHelper helper, BlockPos relative, int times) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(relative);
        RandomSource random = RandomSource.create(42);
        for (int i = 0; i < times; i++) {
            if (!level.getBlockState(pos).is(Blocks.FIRE)) {
                helper.setBlock(relative, Blocks.FIRE);
            }
            BlockState fire = level.getBlockState(pos);
            fire.tick(level, pos, random);
        }
    }

    /** Une planche autour du foyer a disparu, ou un autre feu s'est allumé. */
    private static boolean spread(GameTestHelper helper, BlockPos fire) {
        for (BlockPos cell : BlockPos.betweenClosed(fire.offset(-1, -1, -1), fire.offset(1, 1, 1))) {
            if (cell.getY() < fire.getY() ? !is(helper, cell, Blocks.OAK_PLANKS)
                    : !cell.equals(fire) && is(helper, cell, Blocks.FIRE)) {
                return true;
            }
        }
        return false;
    }

    private static boolean is(GameTestHelper helper, BlockPos pos, Block block) {
        return helper.getBlockState(pos).is(block);
    }
}
