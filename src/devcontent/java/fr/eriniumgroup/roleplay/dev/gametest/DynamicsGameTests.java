package fr.eriniumgroup.roleplay.dev.gametest;

import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.BaseCoralPlantTypeBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.PitcherCropBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.SculkSpreader;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * La croissance, la fonte et la dégradation naturelles, arrêtées par des mixins. Chaque essai passe par la vraie méthode du
 * jeu, dans la région et à une case témoin hors d'elle ; le témoin est vérifié en premier.
 */
@GameTestHolder("erinium_roleplay")
@PrefixGameTestTemplate(false)
public final class DynamicsGameTests {

    private static final String TEMPLATE = "vide";
    private static final String BATCH = "dynamique";
    /** À part : ces essais changent le biome et la pluie. */
    private static final String WEATHER = "meteo";
    private static final BlockPos MIN = new BlockPos(0, 1, 0);
    private static final BlockPos MAX = new BlockPos(2, 4, 4);
    private static final BlockPos INSIDE = new BlockPos(1, 2, 2);
    private static final BlockPos OUTSIDE = new BlockPos(4, 2, 2);

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void iceDoesNotMelt(GameTestHelper helper) {
        compare(helper, "ice", Flags.ICE_MELT, pos -> lit(helper, pos, Blocks.ICE),
                pos -> randomTicks(helper, pos, 1), pos -> !is(helper, pos, Blocks.ICE));
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void frostedIceDoesNotMelt(GameTestHelper helper) {
        compare(helper, "frosted", Flags.FROSTED_ICE_MELT, pos -> lit(helper, pos, Blocks.FROSTED_ICE),
                pos -> scheduledTicks(helper, pos, 100), pos -> !is(helper, pos, Blocks.FROSTED_ICE));
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void snowDoesNotMelt(GameTestHelper helper) {
        compare(helper, "snowmelt", Flags.SNOW_MELT, pos -> {
            helper.setBlock(pos.below(), Blocks.STONE);
            lit(helper, pos, Blocks.SNOW);
        }, pos -> randomTicks(helper, pos, 1), pos -> !is(helper, pos, Blocks.SNOW));
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void leavesDoNotDecay(GameTestHelper helper) {
        compare(helper, "leaves", Flags.LEAF_DECAY, pos -> helper.setBlock(pos, Blocks.OAK_LEAVES.defaultBlockState()
                        .setValue(LeavesBlock.DISTANCE, 7).setValue(LeavesBlock.PERSISTENT, false)),
                pos -> randomTicks(helper, pos, 1), pos -> !is(helper, pos, Blocks.OAK_LEAVES));
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void grassDoesNotSpread(GameTestHelper helper) {
        spreading(helper, "grass", Flags.GRASS_SPREAD, Blocks.GRASS_BLOCK);
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void myceliumDoesNotSpread(GameTestHelper helper) {
        spreading(helper, "mycelium", Flags.MYCELIUM_SPREAD, Blocks.MYCELIUM);
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void mushroomsDoNotSpread(GameTestHelper helper) {
        try (RegionFixture region = RegionFixture.define(helper, "mushroom", MIN, MAX)) {
            region.region().setFlag(Flags.MUSHROOMS, StateFlag.State.DENY);
            // Le jeu cesse de propager au-delà de cinq champignons proches : les deux cases sont jouées l'une après l'autre.
            boolean inside = mushroom(helper, INSIDE);
            for (BlockPos cell : square(INSIDE)) {
                helper.setBlock(cell, Blocks.AIR);
            }
            helper.assertTrue(mushroom(helper, OUTSIDE), "mushroom-growth : le temoin n'a pas change");
            helper.assertTrue(!inside, "mushroom-growth : change dans la region");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void vineBlocksDoNotSpread(GameTestHelper helper) {
        compare(helper, "vine", Flags.VINE_GROWTH, pos -> {
            helper.setBlock(pos.north(), Blocks.STONE);
            helper.setBlock(pos.north().above(), Blocks.STONE);
            helper.setBlock(pos.above(), Blocks.VINE.defaultBlockState().setValue(VineBlock.NORTH, true));
        }, pos -> randomTicks(helper, pos.above(), 200), pos -> {
            for (BlockPos cell : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 2, 1))) {
                if (!cell.equals(pos.above()) && is(helper, cell, Blocks.VINE)) {
                    return true;
                }
            }
            return false;
        });
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void amethystDoesNotGrow(GameTestHelper helper) {
        compare(helper, "amethyst", Flags.ROCK_GROWTH, pos -> helper.setBlock(pos, Blocks.BUDDING_AMETHYST),
                pos -> randomTicks(helper, pos, 200), pos -> {
                    for (Direction side : Direction.values()) {
                        if (!helper.getBlockState(pos.relative(side)).isAir()) {
                            return true;
                        }
                    }
                    return false;
                });
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void dripstoneDoesNotGrow(GameTestHelper helper) {
        compare(helper, "dripstone", Flags.ROCK_GROWTH, pos -> {
            helper.setBlock(pos.above(), Blocks.DRIPSTONE_BLOCK);
            helper.setBlock(pos, Blocks.POINTED_DRIPSTONE.defaultBlockState()
                    .setValue(PointedDripstoneBlock.TIP_DIRECTION, Direction.DOWN));
        }, pos -> {
            helper.setBlock(pos.above(2), Blocks.WATER);
            randomTicks(helper, pos, 2000);
        }, pos -> !helper.getBlockState(pos.below()).isAir());
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void sculkDoesNotSpread(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        try (RegionFixture region = RegionFixture.define(helper, "sculk", MIN, MAX)) {
            region.region().setFlag(Flags.SCULK_GROWTH, StateFlag.State.DENY);
            // L'intérieur est jugé avant que le témoin ne parte : il pourrait déborder dans la région.
            boolean inside = sculk(helper, level, INSIDE);
            helper.assertTrue(sculk(helper, level, OUTSIDE), "sculk-growth : le temoin n'a pas change");
            helper.assertTrue(!inside, "sculk-growth : change dans la region");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void pitcherCropDoesNotGrow(GameTestHelper helper) {
        compare(helper, "pitcher", Flags.CROP_GROWTH, pos -> {
            helper.setBlock(pos.below(), Blocks.FARMLAND);
            helper.setBlock(pos.north(), Blocks.GLOWSTONE);
        }, pos -> {
            helper.setBlock(pos, Blocks.PITCHER_CROP);
            randomTicks(helper, pos, 200);
        }, pos -> is(helper, pos, Blocks.PITCHER_CROP) && helper.getBlockState(pos).getValue(PitcherCropBlock.AGE) > 0);
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void bambooSaplingDoesNotGrow(GameTestHelper helper) {
        compare(helper, "bamboo", Flags.CROP_GROWTH, pos -> {
            helper.setBlock(pos.below(), Blocks.DIRT);
            helper.setBlock(pos.north(), Blocks.GLOWSTONE);
        }, pos -> {
            helper.setBlock(pos, Blocks.BAMBOO_SAPLING);
            randomTicks(helper, pos, 100);
        }, pos -> !helper.getBlockState(pos.above()).isAir());
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void farmlandDoesNotTurnToDirt(GameTestHelper helper) {
        compare(helper, "soildry", Flags.SOIL_DRY, pos -> helper.setBlock(pos, Blocks.FARMLAND),
                pos -> randomTicks(helper, pos, 1), pos -> is(helper, pos, Blocks.DIRT));
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void farmlandMoistureDoesNotChange(GameTestHelper helper) {
        compare(helper, "moisture", Flags.MOISTURE_CHANGE,
                pos -> helper.setBlock(pos, Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7)),
                pos -> randomTicks(helper, pos, 1), pos -> is(helper, pos, Blocks.FARMLAND)
                        && helper.getBlockState(pos).getValue(FarmBlock.MOISTURE) < 7);
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void coralBlockDoesNotFade(GameTestHelper helper) {
        compare(helper, "coral", Flags.CORAL_FADE, pos -> helper.setBlock(pos, Blocks.TUBE_CORAL_BLOCK),
                pos -> scheduledTicks(helper, pos, 1), pos -> !is(helper, pos, Blocks.TUBE_CORAL_BLOCK));
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void coralPlantsAndFansDoNotFade(GameTestHelper helper) {
        compare(helper, "coralplant", Flags.CORAL_FADE, pos -> {
            helper.setBlock(pos.below(), Blocks.STONE);
            helper.setBlock(pos.below().north(), Blocks.STONE);
            helper.setBlock(pos.north(), Blocks.STONE);
            // Les coraux sont posés gorgés d'eau par défaut : à sec, ils blanchissent.
            helper.setBlock(pos, Blocks.TUBE_CORAL.defaultBlockState().setValue(BaseCoralPlantTypeBlock.WATERLOGGED, false));
            helper.setBlock(pos.north().above(), Blocks.TUBE_CORAL_FAN.defaultBlockState()
                    .setValue(BaseCoralPlantTypeBlock.WATERLOGGED, false));
            helper.setBlock(pos.above(), Blocks.TUBE_CORAL_WALL_FAN.defaultBlockState()
                    .setValue(BaseCoralPlantTypeBlock.WATERLOGGED, false));
        }, pos -> {
            scheduledTicks(helper, pos, 1);
            scheduledTicks(helper, pos.north().above(), 1);
            scheduledTicks(helper, pos.above(), 1);
        }, pos -> !is(helper, pos, Blocks.TUBE_CORAL) || !is(helper, pos.north().above(), Blocks.TUBE_CORAL_FAN)
                || !is(helper, pos.above(), Blocks.TUBE_CORAL_WALL_FAN));
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void copperDoesNotWeather(GameTestHelper helper) {
        compare(helper, "copper", Flags.COPPER_FADE, pos -> {
            helper.setBlock(pos, Blocks.COPPER_BLOCK);
            helper.setBlock(pos.above(), Blocks.CUT_COPPER_STAIRS);
            helper.setBlock(pos.north(), Blocks.CUT_COPPER_SLAB);
        }, pos -> {
            randomTicks(helper, pos, 3000);
            randomTicks(helper, pos.above(), 3000);
            randomTicks(helper, pos.north(), 3000);
        }, pos -> !is(helper, pos, Blocks.COPPER_BLOCK) || !is(helper, pos.above(), Blocks.CUT_COPPER_STAIRS)
                || !is(helper, pos.north(), Blocks.CUT_COPPER_SLAB));
    }

    @GameTest(template = TEMPLATE, batch = WEATHER)
    public static void snowDoesNotFall(GameTestHelper helper) {
        weather(helper, "snowfall", Flags.SNOW_FALL, pos -> helper.setBlock(pos.below(), Blocks.STONE),
                pos -> is(helper, pos, Blocks.SNOW));
    }

    @GameTest(template = TEMPLATE, batch = WEATHER)
    public static void iceDoesNotForm(GameTestHelper helper) {
        weather(helper, "iceform", Flags.ICE_FORM, pos -> {
            BlockPos water = pos.below();
            helper.setBlock(water.below(), Blocks.STONE);
            for (Direction side : Direction.Plane.HORIZONTAL) {
                helper.setBlock(water.relative(side), Blocks.STONE);
            }
            helper.setBlock(water, Blocks.WATER);
        }, pos -> is(helper, pos.below(), Blocks.ICE));
    }

    /** Pose le décor aux deux endroits, attend la lumière, déclenche, puis compare. */
    private static void compare(GameTestHelper helper, String id, StateFlag flag, Consumer<BlockPos> setup,
                                Consumer<BlockPos> trigger, Predicate<BlockPos> changed) {
        RegionFixture region = RegionFixture.define(helper, id, MIN, MAX);
        region.region().setFlag(flag, StateFlag.State.DENY);
        setup.accept(INSIDE);
        setup.accept(OUTSIDE);
        helper.runAfterDelay(5, () -> {
            try (region) {
                trigger.accept(INSIDE);
                trigger.accept(OUTSIDE);
                helper.assertTrue(changed.test(OUTSIDE), flag.getName() + " : le temoin n'a pas change");
                helper.assertTrue(!changed.test(INSIDE), flag.getName() + " : change dans la region");
                helper.succeed();
            }
        });
    }

    private static void spreading(GameTestHelper helper, String id, StateFlag flag, Block spreader) {
        compare(helper, id, flag, pos -> {
            helper.setBlock(pos.north(), Blocks.GLOWSTONE);
            helper.setBlock(pos.below(), spreader);
            for (BlockPos dirt : dirtAround(pos)) {
                helper.setBlock(dirt, Blocks.DIRT);
            }
        }, pos -> randomTicks(helper, pos.below(), 200),
                pos -> dirtAround(pos).stream().anyMatch(cell -> is(helper, cell, spreader)));
    }

    private static Set<BlockPos> dirtAround(BlockPos pos) {
        BlockPos center = pos.below();
        return Set.of(center.west(), center.north(), center.south());
    }

    private static Set<BlockPos> square(BlockPos center) {
        Set<BlockPos> cells = new HashSet<>();
        for (BlockPos cell : BlockPos.betweenClosed(center.offset(-1, 0, -1), center.offset(1, 0, 1))) {
            cells.add(cell.immutable());
        }
        return cells;
    }

    /**
     * Neige et gel : biome froid, pluie, et assez de tirages pour toucher chaque colonne du chunk. Les structures d'essai
     * sont sous terre, la météo agit à la surface : les deux cases y sont remontées.
     */
    private static void weather(GameTestHelper helper, String id, StateFlag flag, Consumer<BlockPos> setup,
                                Predicate<BlockPos> changed) {
        ServerLevel level = helper.getLevel();
        BlockPos inside = surface(helper, INSIDE);
        BlockPos outside = surface(helper, OUTSIDE);
        BlockPos from = helper.absolutePos(new BlockPos(-4, Math.min(inside.getY(), outside.getY()) - 4, -4));
        BlockPos to = helper.absolutePos(new BlockPos(8, Math.max(inside.getY(), outside.getY()) + 4, 8));
        level.getServer().getCommands().performPrefixedCommand(
                level.getServer().createCommandSourceStack().withSuppressedOutput(),
                "fillbiome " + from.getX() + " " + from.getY() + " " + from.getZ() + " "
                        + to.getX() + " " + to.getY() + " " + to.getZ() + " minecraft:snowy_plains");
        try (RegionFixture region = RegionFixture.define(helper, id, new BlockPos(0, inside.getY() - 3, 0),
                new BlockPos(2, inside.getY() + 3, 4))) {
            region.region().setFlag(flag, StateFlag.State.DENY);
            helper.setBlock(inside, Blocks.AIR);
            helper.setBlock(outside, Blocks.AIR);
            setup.accept(inside);
            setup.accept(outside);
            Set<LevelChunk> chunks = new HashSet<>();
            chunks.add(level.getChunkAt(helper.absolutePos(inside)));
            chunks.add(level.getChunkAt(helper.absolutePos(outside)));
            level.setRainLevel(1.0F);
            for (LevelChunk chunk : chunks) {
                for (int i = 0; i < 60_000; i++) {
                    level.tickChunk(chunk, 0);
                }
            }
            level.setRainLevel(0.0F);
            helper.assertTrue(changed.test(outside), flag.getName() + " : le temoin n'a pas change");
            helper.assertTrue(!changed.test(inside), flag.getName() + " : change dans la region");
        }
        helper.succeed();
    }

    /** La première case libre au-dessus du sol, dans la colonne de la position donnée. */
    private static BlockPos surface(GameTestHelper helper, BlockPos relative) {
        BlockPos column = helper.absolutePos(relative);
        int top = helper.getLevel().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, column).getY();
        return relative.above(top - column.getY());
    }

    /** Un bloc avec de la pierre lumineuse à côté. */
    private static void lit(GameTestHelper helper, BlockPos pos, Block block) {
        helper.setBlock(pos.north(), Blocks.GLOWSTONE);
        helper.setBlock(pos, block);
    }

    private static boolean mushroom(GameTestHelper helper, BlockPos pos) {
        for (BlockPos floor : square(pos.below())) {
            helper.setBlock(floor, Blocks.PODZOL);
        }
        helper.setBlock(pos, Blocks.BROWN_MUSHROOM);
        randomTicks(helper, pos, 400);
        return square(pos).stream().filter(cell -> is(helper, cell, Blocks.BROWN_MUSHROOM)).count() > 1;
    }

    private static boolean sculk(GameTestHelper helper, ServerLevel level, BlockPos pos) {
        for (BlockPos floor : square(pos.below())) {
            helper.setBlock(floor, Blocks.STONE);
        }
        SculkSpreader spreader = SculkSpreader.createLevelSpreader();
        BlockPos start = helper.absolutePos(pos);
        spreader.addCursors(start, 200);
        RandomSource random = RandomSource.create(42);
        for (int i = 0; i < 100; i++) {
            spreader.updateCursors(level, start, random, true);
        }
        for (BlockPos cell : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 0, 1))) {
            if (is(helper, cell, Blocks.SCULK) || is(helper, cell, Blocks.SCULK_VEIN)) {
                return true;
            }
        }
        return false;
    }

    private static boolean is(GameTestHelper helper, BlockPos pos, Block block) {
        return helper.getBlockState(pos).is(block);
    }

    private static void randomTicks(GameTestHelper helper, BlockPos relative, int count) {
        BlockPos pos = helper.absolutePos(relative);
        RandomSource random = RandomSource.create(42);
        for (int i = 0; i < count; i++) {
            BlockState state = helper.getLevel().getBlockState(pos);
            state.randomTick(helper.getLevel(), pos, random);
        }
    }

    private static void scheduledTicks(GameTestHelper helper, BlockPos relative, int count) {
        BlockPos pos = helper.absolutePos(relative);
        RandomSource random = RandomSource.create(42);
        for (int i = 0; i < count; i++) {
            BlockState state = helper.getLevel().getBlockState(pos);
            state.tick(helper.getLevel(), pos, random);
        }
    }
}
