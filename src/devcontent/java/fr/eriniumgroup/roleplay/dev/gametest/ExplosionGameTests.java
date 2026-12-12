package fr.eriniumgroup.roleplay.dev.gametest;

import net.minecraftforge.common.util.FakePlayer;
import net.minecraft.world.entity.LivingEntity;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import com.sk89q.worldguard.protection.managers.RegionManager;
import com.sk89q.worldguard.protection.regions.GlobalProtectedRegion;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import fr.eriniumgroup.roleplay.protection.ProtectionFeature;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import javax.annotation.Nullable;

/** Les explosions epargnent les zones dont le flag de leur origine est refuse. Puissance faible : rien ne deborde. */
@GameTestHolder("erinium_roleplay")
@PrefixGameTestTemplate(false)
public final class ExplosionGameTests {

    private static final String TEMPLATE = "vide";
    private static final String BATCH = "explosions";
    private static final float POWER = 1.5f;
    private static final BlockPos FLOOR = new BlockPos(2, 1, 2);
    private static final BlockPos MIN = new BlockPos(0, 1, 0);
    private static final BlockPos MAX = new BlockPos(4, 4, 4);
    /** Juste au-dessus du bloc du milieu. */
    private static final Vec3 CENTER = new Vec3(2.5, 2.2, 2.5);

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void explosionKeepsBlocksInDenyRegion(GameTestHelper helper) {
        helper.setBlock(FLOOR, Blocks.DIRT);
        try (RegionFixture fixture = RegionFixture.define(helper, "t7_garde", MIN, MAX)) {
            fixture.region().setFlag(Flags.OTHER_EXPLOSION, StateFlag.State.DENY);
            explode(helper, null, CENTER);
            helper.assertBlockPresent(Blocks.DIRT, FLOOR);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void explosionOnBorderDestroysOnlyOutside(GameTestHelper helper) {
        BlockPos outside = new BlockPos(3, 1, 2);
        helper.setBlock(FLOOR, Blocks.DIRT);
        helper.setBlock(outside, Blocks.DIRT);
        try (RegionFixture fixture = RegionFixture.define(helper, "t7_bord", MIN, new BlockPos(2, 4, 4))) {
            fixture.region().setFlag(Flags.OTHER_EXPLOSION, StateFlag.State.DENY);
            explode(helper, null, new Vec3(3.0, 2.2, 2.5));
            helper.assertBlockPresent(Blocks.DIRT, FLOOR);
            helper.assertBlockPresent(Blocks.AIR, outside);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void tntDenyDoesNotStopCreeperFlag(GameTestHelper helper) {
        helper.setBlock(FLOOR, Blocks.DIRT);
        Vec3 center = helper.absoluteVec(CENTER);
        PrimedTnt tnt = new PrimedTnt(helper.getLevel(), center.x, center.y, center.z, null);
        Creeper creeper = EntityType.CREEPER.create(helper.getLevel());
        creeper.moveTo(center);
        try (RegionFixture fixture = RegionFixture.define(helper, "t7_tnt", MIN, MAX)) {
            fixture.region().setFlag(Flags.TNT, StateFlag.State.DENY);
            explode(helper, tnt, CENTER);
            helper.assertBlockPresent(Blocks.DIRT, FLOOR);
            explode(helper, creeper, CENTER);
            helper.assertBlockPresent(Blocks.AIR, FLOOR);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void explosionSparesFramesStandsAndAnimals(GameTestHelper helper) {
        helper.setBlock(FLOOR, Blocks.DIRT);
        ItemFrame frame = new ItemFrame(helper.getLevel(), helper.absolutePos(FLOOR.above()), Direction.UP);
        helper.getLevel().addFreshEntity(frame);
        try (RegionFixture fixture = RegionFixture.define(helper, "t7_cadre", MIN, MAX)) {
            // Le flag du cadre suffit, l'explosion elle-meme restant permise.
            fixture.region().setFlag(Flags.ENTITY_ITEM_FRAME_DESTROY, StateFlag.State.DENY);
            explode(helper, null, CENTER);
            helper.assertTrue(frame.isAlive(), "cadre detruit");

            // Flag de l'explosion refuse : porte-armure et animal sont epargnes aussi.
            fixture.region().setFlag(Flags.OTHER_EXPLOSION, StateFlag.State.DENY);
            ArmorStand stand = helper.spawn(EntityType.ARMOR_STAND, new BlockPos(1, 2, 2));
            Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(3, 2, 2));
            float health = pig.getHealth();
            explode(helper, null, CENTER);
            helper.assertTrue(stand.isAlive(), "porte-armure detruit");
            helper.assertTrue(pig.getHealth() == health, "animal blesse : " + pig.getHealth());
            frame.discard();
            stand.discard();
            pig.discard();
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void creeperFromOutsideDoesNotBreakRegion(GameTestHelper helper) {
        BlockPos outside = new BlockPos(3, 1, 2);
        helper.setBlock(FLOOR, Blocks.DIRT);
        helper.setBlock(outside, Blocks.DIRT);
        Creeper creeper = EntityType.CREEPER.create(helper.getLevel());
        creeper.moveTo(helper.absoluteVec(new Vec3(3.5, 2.2, 2.5)));
        try (RegionFixture ignored = RegionFixture.define(helper, "f_creeper", MIN, new BlockPos(2, 4, 4))) {
            explode(helper, creeper, new Vec3(3.0, 2.2, 2.5));
            helper.assertBlockPresent(Blocks.DIRT, FLOOR);
            helper.assertBlockPresent(Blocks.AIR, outside);
        }
        helper.succeed();
    }

    /** Lit, ancre : aucune entite, le centre de l'explosion dit d'ou elle part. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void explosionFromOutsideSparesRegionContent(GameTestHelper helper) {
        BlockPos outside = new BlockPos(3, 1, 2);
        helper.setBlock(FLOOR, Blocks.DIRT);
        helper.setBlock(outside, Blocks.DIRT);
        ItemFrame frame = new ItemFrame(helper.getLevel(), helper.absolutePos(FLOOR.above()), Direction.UP);
        helper.getLevel().addFreshEntity(frame);
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(1, 2, 2));
        float health = pig.getHealth();
        try (RegionFixture ignored = RegionFixture.define(helper, "f_dehors", MIN, new BlockPos(2, 4, 4))) {
            explode(helper, null, new Vec3(3.0, 2.2, 2.5));
            helper.assertBlockPresent(Blocks.DIRT, FLOOR);
            helper.assertBlockPresent(Blocks.AIR, outside);
            helper.assertTrue(frame.isAlive(), "cadre detruit");
            helper.assertTrue(pig.getHealth() == health, "animal blesse : " + pig.getHealth());
        }
        frame.discard();
        pig.discard();
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void tntExplodesWhereNoFlagForbidsIt(GameTestHelper helper) {
        helper.setBlock(FLOOR, Blocks.DIRT);
        explode(helper, tnt(helper, null), CENTER);
        helper.assertBlockPresent(Blocks.AIR, FLOOR);
        helper.succeed();
    }

    /** La TNT d'un joueur suit ses droits, pas l'endroit ou elle explose. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void playerTntObeysMembership(GameTestHelper helper) {
        helper.setBlock(FLOOR, Blocks.DIRT);
        FakePlayer stranger = GameTestPlayers.stranger(helper, "F_TntEtranger");
        FakePlayer member = GameTestPlayers.stranger(helper, "F_TntMembre");
        try (RegionFixture fixture = RegionFixture.define(helper, "f_tnt", MIN, MAX)) {
            fixture.region().getMembers().addPlayer(member.getUUID());
            explode(helper, tnt(helper, stranger), CENTER);
            helper.assertBlockPresent(Blocks.DIRT, FLOOR);
            explode(helper, tnt(helper, member), CENTER);
            helper.assertBlockPresent(Blocks.AIR, FLOOR);
        }
        helper.succeed();
    }

    private static PrimedTnt tnt(GameTestHelper helper, @Nullable LivingEntity owner) {
        Vec3 center = helper.absoluteVec(CENTER);
        return new PrimedTnt(helper.getLevel(), center.x, center.y, center.z, owner);
    }

    // Lot a part : un flag global vaut pour tous les essais en cours.
    @GameTest(template = TEMPLATE, batch = "regions_global_explosion")
    public static void globalOtherExplosionDeny(GameTestHelper helper) {
        helper.setBlock(FLOOR, Blocks.DIRT);
        RegionManager regions = ProtectionFeature.regions(helper.getLevel());
        ProtectedRegion global = regions.getRegion(ProtectedRegion.GLOBAL_REGION);
        if (global == null) {
            global = new GlobalProtectedRegion(ProtectedRegion.GLOBAL_REGION);
            regions.addRegion(global);
        }
        global.setFlag(Flags.OTHER_EXPLOSION, StateFlag.State.DENY);
        try {
            explode(helper, null, CENTER);
            helper.assertBlockPresent(Blocks.DIRT, FLOOR);
        } finally {
            global.setFlag(Flags.OTHER_EXPLOSION, null);
        }
        helper.succeed();
    }

    private static void explode(GameTestHelper helper, @Nullable Entity source, Vec3 relative) {
        Vec3 center = helper.absoluteVec(relative);
        helper.getLevel().explode(source, center.x, center.y, center.z, POWER, Level.ExplosionInteraction.BLOCK);
    }
}
