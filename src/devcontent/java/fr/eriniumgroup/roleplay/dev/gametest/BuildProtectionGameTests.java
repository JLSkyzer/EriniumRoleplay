package fr.eriniumgroup.roleplay.dev.gametest;

import net.minecraftforge.common.ForgeHooks;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.EntityType;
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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Casser, poser et utiliser dans une region : les gestes passent par le mode de jeu du serveur, comme ceux d'un joueur. */
@GameTestHolder("erinium_roleplay")
@PrefixGameTestTemplate(false)
public final class BuildProtectionGameTests {

    private static final String TEMPLATE = "vide";
    private static final BlockPos FLOOR = new BlockPos(2, 1, 2);
    private static final BlockPos ABOVE = FLOOR.above();
    private static final BlockPos MIN = new BlockPos(0, 1, 0);
    private static final BlockPos MAX = new BlockPos(4, 4, 4);

    @GameTest(template = TEMPLATE)
    public static void strangerCannotBreakInRegion(GameTestHelper helper) {
        helper.setBlock(FLOOR, Blocks.STONE);
        FakePlayer stranger = player(helper, "T6Casse");
        try (RegionFixture ignored = RegionFixture.define(helper, "t6_casse", MIN, MAX)) {
            stranger.gameMode.destroyBlock(helper.absolutePos(FLOOR));
            helper.assertBlockPresent(Blocks.STONE, FLOOR);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void ownerCanBreak(GameTestHelper helper) {
        helper.setBlock(FLOOR, Blocks.STONE);
        FakePlayer owner = player(helper, "T6Proprio");
        try (RegionFixture fixture = RegionFixture.define(helper, "t6_proprio", MIN, MAX)) {
            fixture.region().getOwners().addPlayer(owner.getUUID());
            owner.gameMode.destroyBlock(helper.absolutePos(FLOOR));
            helper.assertBlockPresent(Blocks.AIR, FLOOR);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void breakOutsideRegionAllowed(GameTestHelper helper) {
        BlockPos outside = new BlockPos(3, 1, 2);
        helper.setBlock(outside, Blocks.STONE);
        FakePlayer stranger = player(helper, "T6Dehors");
        try (RegionFixture ignored = RegionFixture.define(helper, "t6_dehors", MIN, new BlockPos(1, 4, 4))) {
            stranger.gameMode.destroyBlock(helper.absolutePos(outside));
            helper.assertBlockPresent(Blocks.AIR, outside);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void operatorBuildsInOthersRegion(GameTestHelper helper) {
        helper.setBlock(FLOOR, Blocks.STONE);
        FakePlayer operator = GameTestPlayers.admin(helper, "F_Operateur");
        operator.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        try (RegionFixture ignored = RegionFixture.define(helper, "f_operateur", MIN, MAX)) {
            operator.gameMode.destroyBlock(helper.absolutePos(FLOOR));
            helper.assertBlockPresent(Blocks.AIR, FLOOR);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void mobTramplesWhereNoFlagForbidsIt(GameTestHelper helper) {
        Pig pig = EntityType.PIG.create(helper.getLevel());
        // Deux cases : la reponse d'une case est gardee deux ticks, comme dans le plugin.
        BlockPos free = helper.absolutePos(new BlockPos(3, 1, 2));
        BlockPos kept = helper.absolutePos(new BlockPos(0, 1, 2));
        try (RegionFixture fixture = RegionFixture.define(helper, "f_labour", MIN, new BlockPos(1, 4, 4))) {
            fixture.region().setFlag(Flags.TRAMPLE_BLOCKS, StateFlag.State.DENY);
            helper.assertTrue(ForgeHooks.onFarmlandTrample(helper.getLevel(), free, Blocks.DIRT.defaultBlockState(), 10, pig),
                    "pietinement refuse hors de toute region");
            helper.assertTrue(!ForgeHooks.onFarmlandTrample(helper.getLevel(), kept, Blocks.DIRT.defaultBlockState(), 10, pig),
                    "pietinement permis malgre deny");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void strangerCannotPlaceInRegion(GameTestHelper helper) {
        helper.setBlock(FLOOR, Blocks.STONE);
        FakePlayer stranger = player(helper, "T6Pose");
        ItemStack blocks = new ItemStack(Items.COBBLESTONE, 5);
        stranger.setItemInHand(InteractionHand.MAIN_HAND, blocks);
        try (RegionFixture ignored = RegionFixture.define(helper, "t6_pose", MIN, MAX)) {
            click(helper, stranger, FLOOR);
            helper.assertBlockPresent(Blocks.AIR, ABOVE);
            helper.assertTrue(blocks.getCount() == 5, "bloc consomme : " + blocks.getCount());
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void bucketCannotBeEmptiedInRegion(GameTestHelper helper) {
        helper.setBlock(FLOOR, Blocks.STONE);
        FakePlayer stranger = player(helper, "T6Seau");
        stranger.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
        // Debout au-dessus du sol, le regard a la verticale : le seau vise la face du dessus.
        BlockPos above = helper.absolutePos(ABOVE);
        stranger.moveTo(above.getX() + 0.5, above.getY(), above.getZ() + 0.5, 0, 90);
        try (RegionFixture ignored = RegionFixture.define(helper, "t6_seau", MIN, MAX)) {
            stranger.gameMode.useItem(stranger, helper.getLevel(), stranger.getMainHandItem(), InteractionHand.MAIN_HAND);
            helper.assertBlockPresent(Blocks.AIR, ABOVE);
            helper.assertTrue(stranger.getMainHandItem().is(Items.WATER_BUCKET), "seau vide : " + stranger.getMainHandItem());
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void strangerCannotOpenChest(GameTestHelper helper) {
        helper.setBlock(FLOOR, Blocks.CHEST);
        FakePlayer stranger = player(helper, "T6Coffre");
        try (RegionFixture ignored = RegionFixture.define(helper, "t6_coffre", MIN, MAX)) {
            InteractionResult result = click(helper, stranger, FLOOR);
            helper.assertTrue(!result.consumesAction(), "coffre ouvert : " + result);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void useAllowFlagLetsStrangerUseDoor(GameTestHelper helper) {
        helper.setBlock(FLOOR, Blocks.OAK_DOOR);
        helper.setBlock(ABOVE, Blocks.OAK_DOOR.defaultBlockState()
                .setValue(DoorBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        FakePlayer stranger = player(helper, "T6Porte");
        try (RegionFixture fixture = RegionFixture.define(helper, "t6_porte", MIN, MAX)) {
            click(helper, stranger, FLOOR);
            helper.assertBlockProperty(FLOOR, DoorBlock.OPEN, false);

            fixture.region().setFlag(Flags.USE, StateFlag.State.ALLOW);
            click(helper, stranger, FLOOR);
            helper.assertBlockProperty(FLOOR, DoorBlock.OPEN, true);
        }
        helper.succeed();
    }

    // Lot a part : un flag global vaut pour tous les essais en cours.
    @GameTest(template = TEMPLATE, batch = "regions_global_build")
    public static void globalBlockBreakDeny(GameTestHelper helper) {
        helper.setBlock(FLOOR, Blocks.STONE);
        FakePlayer stranger = player(helper, "T6Global");
        RegionManager regions = ProtectionFeature.regions(helper.getLevel());
        ProtectedRegion global = regions.getRegion(ProtectedRegion.GLOBAL_REGION);
        if (global == null) {
            global = new GlobalProtectedRegion(ProtectedRegion.GLOBAL_REGION);
            regions.addRegion(global);
        }
        global.setFlag(Flags.BLOCK_BREAK, StateFlag.State.DENY);
        try {
            stranger.gameMode.destroyBlock(helper.absolutePos(FLOOR));
            helper.assertBlockPresent(Blocks.STONE, FLOOR);
        } finally {
            global.setFlag(Flags.BLOCK_BREAK, null);
        }
        helper.succeed();
    }

    private static FakePlayer player(GameTestHelper helper, String name) {
        FakePlayer player = GameTestPlayers.stranger(helper, name);
        player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        return player;
    }

    /** Clic droit sur la face du dessus d'un bloc, avec ce que le joueur tient. */
    private static InteractionResult click(GameTestHelper helper, FakePlayer player, BlockPos relative) {
        BlockPos pos = helper.absolutePos(relative);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false);
        return player.gameMode.useItemOn(player, helper.getLevel(), player.getMainHandItem(),
                InteractionHand.MAIN_HAND, hit);
    }
}
