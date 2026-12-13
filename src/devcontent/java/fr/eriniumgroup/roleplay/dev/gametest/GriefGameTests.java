package fr.eriniumgroup.roleplay.dev.gametest;

import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Ravager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Constructor;

/**
 * Les créatures qui abîment le décor sans événement Forge. Chaque essai passe par la vraie méthode de la créature, dans la
 * région puis à une case témoin hors d'elle.
 */
@GameTestHolder("erinium_roleplay")
@PrefixGameTestTemplate(false)
public final class GriefGameTests {

    private static final String TEMPLATE = "vide";
    private static final String BATCH = "degats";
    private static final BlockPos MIN = new BlockPos(0, 1, 0);
    private static final BlockPos MAX = new BlockPos(2, 4, 4);
    private static final BlockPos INSIDE = new BlockPos(1, 2, 2);
    private static final BlockPos OUTSIDE = new BlockPos(4, 2, 2);

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void endermanCannotTakeFromDenyRegion(GameTestHelper helper) {
        try (RegionFixture region = deny(helper, "take", Flags.ENDER_BUILD)) {
            helper.setBlock(INSIDE, Blocks.DIRT);
            takeBlocks(helper, INSIDE.west());
            boolean kept = is(helper, INSIDE, Blocks.DIRT);
            // Le témoin reste seul à portée : un enderman voisin atteindrait la case de la région.
            helper.setBlock(INSIDE, Blocks.AIR);
            helper.setBlock(OUTSIDE, Blocks.DIRT);
            takeBlocks(helper, OUTSIDE.west());
            helper.assertTrue(!is(helper, OUTSIDE, Blocks.DIRT), "enderman-grief : le temoin n'a pas change");
            helper.assertTrue(kept, "enderman-grief : bloc pris dans la region");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void snowGolemLeavesNoTrailInDenyRegion(GameTestHelper helper) {
        try (RegionFixture region = deny(helper, "trail", Flags.SNOWMAN_TRAILS)) {
            for (BlockPos pos : new BlockPos[] {INSIDE, OUTSIDE}) {
                helper.setBlock(pos.below(), Blocks.STONE);
                place(helper, EntityType.SNOW_GOLEM, pos).aiStep();
            }
            helper.assertTrue(is(helper, OUTSIDE, Blocks.SNOW), "snowman-trails : le temoin n'a pas change");
            helper.assertTrue(!is(helper, INSIDE, Blocks.SNOW), "snowman-trails : neige posee dans la region");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void ravagerLeavesStayInDenyRegion(GameTestHelper helper) {
        try (RegionFixture region = deny(helper, "leaves", Flags.RAVAGER_RAVAGE)) {
            for (BlockPos pos : new BlockPos[] {INSIDE, OUTSIDE}) {
                helper.setBlock(pos.north(), Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
                Ravager ravager = place(helper, EntityType.RAVAGER, pos);
                // Sans IA, aiStep ne déplace pas la créature et ne recalcule donc pas la collision.
                ravager.setNoAi(true);
                ravager.horizontalCollision = true;
                ravager.aiStep();
            }
            helper.assertTrue(!is(helper, OUTSIDE.north(), Blocks.OAK_LEAVES), "ravager-grief : le temoin n'a pas change");
            helper.assertTrue(is(helper, INSIDE.north(), Blocks.OAK_LEAVES), "ravager-grief : feuilles cassees");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void ravagerCropsStayInDenyRegion(GameTestHelper helper) {
        try (RegionFixture region = deny(helper, "trample", Flags.RAVAGER_RAVAGE)) {
            ServerLevel level = helper.getLevel();
            for (BlockPos pos : new BlockPos[] {INSIDE, OUTSIDE}) {
                helper.setBlock(pos.below(), Blocks.FARMLAND);
                helper.setBlock(pos, Blocks.WHEAT);
                BlockPos at = helper.absolutePos(pos);
                BlockState crop = level.getBlockState(at);
                crop.entityInside(level, at, place(helper, EntityType.RAVAGER, pos));
            }
            helper.assertTrue(!is(helper, OUTSIDE, Blocks.WHEAT), "ravager-grief : le temoin n'a pas change");
            helper.assertTrue(is(helper, INSIDE, Blocks.WHEAT), "ravager-grief : culture ecrasee");
        }
        helper.succeed();
    }

    private static RegionFixture deny(GameTestHelper helper, String id, StateFlag flag) {
        RegionFixture region = RegionFixture.define(helper, id, MIN, MAX);
        region.region().setFlag(flag, StateFlag.State.DENY);
        return region;
    }

    /** Une créature posée sans être ajoutée au monde : elle n'agit que quand l'essai l'appelle. */
    private static <T extends Mob> T place(GameTestHelper helper, EntityType<T> type, BlockPos relative) {
        T mob = type.create(helper.getLevel());
        mob.moveTo(helper.absoluteVec(Vec3.atBottomCenterOf(relative)));
        return mob;
    }

    /** La prise de bloc de l'enderman : un objectif privé, appelé assez de fois pour viser chaque case voisine. */
    private static void takeBlocks(GameTestHelper helper, BlockPos at) {
        EnderMan enderman = place(helper, EntityType.ENDERMAN, at);
        try {
            Class<?> type = Class.forName("net.minecraft.world.entity.monster.EnderMan$EndermanTakeBlockGoal");
            Constructor<?> constructor = type.getDeclaredConstructor(EnderMan.class);
            constructor.setAccessible(true);
            Goal goal = (Goal) constructor.newInstance(enderman);
            for (int i = 0; i < 4000 && enderman.getCarriedBlock() == null; i++) {
                goal.tick();
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean is(GameTestHelper helper, BlockPos pos, Block block) {
        return helper.getBlockState(pos).is(block);
    }
}
