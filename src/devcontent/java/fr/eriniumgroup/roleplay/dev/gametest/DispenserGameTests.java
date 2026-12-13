package fr.eriniumgroup.roleplay.dev.gametest;

import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.AreaEffectCloud;
import fr.eriniumgroup.roleplay.protection.logic.ProtectionGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * Les distributeurs, sans aucun flag posé : un distributeur dehors n'agit pas dans la région, un distributeur dedans y
 * agit. La région couvre x = 0 à 2.
 */
@GameTestHolder("erinium_roleplay")
@PrefixGameTestTemplate(false)
public final class DispenserGameTests {

    private static final String TEMPLATE = "vide";
    private static final String BATCH = "distributeur";
    private static final BlockPos MIN = new BlockPos(0, 1, 0);
    private static final BlockPos MAX = new BlockPos(2, 4, 4);
    /** Dehors, tourné vers la région : il vise (2, 2, 2). */
    private static final BlockPos INTO = new BlockPos(3, 2, 2);
    /** Dehors, tourné vers le dehors : il vise (4, 2, 4). */
    private static final BlockPos AWAY = new BlockPos(3, 2, 4);

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void outsideBucketStopsAtBorder(GameTestHelper helper) {
        outsideItem(helper, "bucket", Items.WATER_BUCKET, Blocks.WATER);
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void outsideLighterStopsAtBorder(GameTestHelper helper) {
        outsideItem(helper, "lighter", Items.FLINT_AND_STEEL, Blocks.FIRE);
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void outsideEmptyBucketTakesNoWater(GameTestHelper helper) {
        try (RegionFixture region = RegionFixture.define(helper, "drain", MIN, MAX)) {
            floor(helper);
            helper.setBlock(INTO.west(), Blocks.WATER);
            helper.setBlock(AWAY.east(), Blocks.WATER);
            dispense(helper, INTO, Direction.WEST, Items.BUCKET);
            dispense(helper, AWAY, Direction.EAST, Items.BUCKET);
            helper.assertTrue(!is(helper, AWAY.east(), Blocks.WATER), "seau vide : le temoin n'a pas puise");
            helper.assertTrue(is(helper, INTO.west(), Blocks.WATER), "seau vide : l'eau de la region a ete puisee");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void outsideTntIsNotPrimedInRegion(GameTestHelper helper) {
        try (RegionFixture region = RegionFixture.define(helper, "tnt", MIN, MAX)) {
            floor(helper);
            dispense(helper, INTO, Direction.WEST, Items.TNT);
            dispense(helper, AWAY, Direction.EAST, Items.TNT);
            List<PrimedTnt> inside = tnt(helper, INTO.west());
            List<PrimedTnt> outside = tnt(helper, AWAY.east());
            boolean primed = !inside.isEmpty();
            boolean witness = !outside.isEmpty();
            inside.forEach(PrimedTnt::discard);
            outside.forEach(PrimedTnt::discard);
            helper.assertTrue(witness, "tnt : le temoin n'a pas ete amorce");
            helper.assertTrue(!primed, "tnt amorcee dans la region");
        }
        helper.succeed();
    }

    /** Une TNT sortie d'un distributeur extérieur reste jugée depuis lui, même si elle explose dans la région. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void dispensedTntIsJudgedFromItsDispenser(GameTestHelper helper) {
        RegionFixture region = RegionFixture.define(helper, "origin", MIN, MAX);
        floor(helper);
        BlockPos target = new BlockPos(0, 2, 2);
        helper.setBlock(target, Blocks.OAK_PLANKS);
        dispense(helper, AWAY, Direction.EAST, Items.TNT);
        List<PrimedTnt> primed = tnt(helper, AWAY.east());
        helper.assertTrue(primed.size() == 1, "tnt non amorcee");
        PrimedTnt entity = primed.get(0);
        Vec3 near = helper.absoluteVec(Vec3.atBottomCenterOf(new BlockPos(1, 2, 2)));
        entity.setPos(near.x, near.y, near.z);
        entity.setDeltaMovement(Vec3.ZERO);
        entity.setFuse(2);
        helper.runAfterDelay(10, () -> {
            try (region) {
                helper.assertTrue(entity.isRemoved(), "la tnt n'a pas explose");
                helper.assertTrue(is(helper, target, Blocks.OAK_PLANKS), "tnt du dehors : la region a saute");
                helper.succeed();
            }
        });
    }

    /** Canon : une TNT amorcée dehors puis projetée dans la région reste jugée depuis l'endroit de l'amorçage. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void tntLitOutsideSparesTheRegion(GameTestHelper helper) {
        RegionFixture region = RegionFixture.define(helper, "cannon", MIN, MAX);
        floor(helper);
        BlockPos inside = new BlockPos(0, 2, 2);
        BlockPos outside = new BlockPos(3, 2, 2);
        helper.setBlock(inside, Blocks.OAK_PLANKS);
        helper.setBlock(outside, Blocks.OAK_PLANKS);
        Vec3 lit = helper.absoluteVec(Vec3.atBottomCenterOf(new BlockPos(5, 2, 2)));
        PrimedTnt entity = new PrimedTnt(helper.getLevel(), lit.x, lit.y, lit.z, null);
        helper.getLevel().addFreshEntity(entity);
        Vec3 near = helper.absoluteVec(Vec3.atBottomCenterOf(new BlockPos(1, 2, 2)));
        entity.setPos(near.x, near.y, near.z);
        entity.setDeltaMovement(Vec3.ZERO);
        entity.setFuse(2);
        helper.runAfterDelay(10, () -> {
            try (region) {
                helper.assertTrue(entity.isRemoved(), "la tnt n'a pas explose");
                helper.assertTrue(!is(helper, outside, Blocks.OAK_PLANKS), "canon : le temoin n'a pas saute");
                helper.assertTrue(is(helper, inside, Blocks.OAK_PLANKS), "canon : la region a saute");
                helper.succeed();
            }
        });
    }

    /** Une potion persistante de distributeur qui touche une bête de la région n'y laisse pas de nuage. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void dispensedPotionHittingAMobLeavesNoCloud(GameTestHelper helper) {
        try (RegionFixture region = RegionFixture.define(helper, "cloud", MIN, MAX)) {
            floor(helper);
            helper.assertTrue(cloudAfterHit(helper, new BlockPos(0, 2, 0)), "nuage : le temoin du dedans n'en a pas");
            helper.assertTrue(!cloudAfterHit(helper, INTO), "potion du dehors : un nuage dans la region");
        }
        helper.succeed();
    }

    /** Lance une potion persistante marquée de ce distributeur contre une vache de la région. */
    private static boolean cloudAfterHit(GameTestHelper helper, BlockPos dispenser) {
        ServerLevel level = helper.getLevel();
        Cow cow = EntityType.COW.create(level);
        cow.moveTo(helper.absoluteVec(Vec3.atBottomCenterOf(new BlockPos(1, 2, 2))));
        level.addFreshEntity(cow);
        Vec3 from = helper.absoluteVec(new Vec3(2.6, 2.7, 2.5));
        ThrownPotion potion = new ThrownPotion(level, from.x, from.y, from.z);
        potion.setItem(PotionUtils.setPotion(new ItemStack(Items.LINGERING_POTION), Potions.HARMING));
        ProtectionGuard.markOrigin(potion, helper.absolutePos(dispenser));
        potion.setDeltaMovement(-1.0, 0.0, 0.0);
        level.addFreshEntity(potion);
        potion.tick();
        List<AreaEffectCloud> clouds = level.getEntitiesOfClass(AreaEffectCloud.class,
                new AABB(helper.absolutePos(new BlockPos(1, 2, 2))).inflate(2.0));
        boolean cloud = !clouds.isEmpty();
        helper.assertTrue(potion.isRemoved(), "la potion n'a rien touche");
        clouds.forEach(AreaEffectCloud::discard);
        cow.discard();
        return cloud;
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void outsideFireballLightsNoFire(GameTestHelper helper) {
        RegionFixture region = RegionFixture.define(helper, "fireball", MIN, MAX);
        floor(helper);
        for (int y = 2; y <= 3; y++) {
            for (int z = 1; z <= 3; z++) {
                helper.setBlock(new BlockPos(0, y, z), Blocks.STONE);
            }
        }
        dispense(helper, INTO, Direction.WEST, Items.FIRE_CHARGE);
        for (int y = 2; y <= 3; y++) {
            for (int z = 3; z <= 5; z++) {
                helper.setBlock(new BlockPos(6, y, z), Blocks.STONE);
            }
        }
        dispense(helper, AWAY, Direction.EAST, Items.FIRE_CHARGE);
        helper.runAfterDelay(12, () -> {
            try (region) {
                helper.assertTrue(fire(helper, new BlockPos(4, 2, 3), new BlockPos(5, 3, 5)), "boule de feu : le temoin n'a rien allume");
                helper.assertTrue(!fire(helper, new BlockPos(1, 2, 1), new BlockPos(1, 3, 3)), "boule de feu : feu dans la region");
                helper.succeed();
            }
        });
    }

    /** Garde-fou : un distributeur de la région y agit. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void insideDispenserStillWorks(GameTestHelper helper) {
        try (RegionFixture region = RegionFixture.define(helper, "inside", MIN, MAX)) {
            floor(helper);
            BlockPos dispenser = new BlockPos(0, 2, 0);
            dispense(helper, dispenser, Direction.EAST, Items.WATER_BUCKET);
            helper.assertTrue(is(helper, dispenser.east(), Blocks.WATER), "distributeur de la region bloque");
        }
        helper.succeed();
    }

    private static void outsideItem(GameTestHelper helper, String id, Item item, Block result) {
        try (RegionFixture region = RegionFixture.define(helper, id, MIN, MAX)) {
            floor(helper);
            dispense(helper, INTO, Direction.WEST, item);
            dispense(helper, AWAY, Direction.EAST, item);
            helper.assertTrue(is(helper, AWAY.east(), result), id + " : le temoin n'a pas agi");
            helper.assertTrue(!is(helper, INTO.west(), result), id + " : a agi dans la region");
            DispenserBlockEntity kept = (DispenserBlockEntity) helper.getBlockEntity(INTO);
            helper.assertTrue(kept.getItem(0).is(item), id + " : l'objet refuse a ete consomme");
        }
        helper.succeed();
    }

    private static void floor(GameTestHelper helper) {
        for (int x = 0; x <= 6; x++) {
            for (int z = 0; z <= 5; z++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            }
        }
    }

    private static void dispense(GameTestHelper helper, BlockPos relative, Direction facing, Item item) {
        helper.setBlock(relative, Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, facing));
        DispenserBlockEntity dispenser = (DispenserBlockEntity) helper.getBlockEntity(relative);
        dispenser.setItem(0, new ItemStack(item));
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(relative);
        level.getBlockState(pos).tick(level, pos, RandomSource.create(42));
    }

    private static List<PrimedTnt> tnt(GameTestHelper helper, BlockPos relative) {
        return helper.getLevel().getEntitiesOfClass(PrimedTnt.class, new AABB(helper.absolutePos(relative)).inflate(0.2));
    }

    private static boolean fire(GameTestHelper helper, BlockPos from, BlockPos to) {
        for (BlockPos cell : BlockPos.betweenClosed(from, to)) {
            if (is(helper, cell, Blocks.FIRE)) {
                return true;
            }
        }
        return false;
    }

    private static boolean is(GameTestHelper helper, BlockPos pos, Block block) {
        return helper.getBlockState(pos).is(block);
    }
}
