package fr.eriniumgroup.roleplay.dev.gametest;

import com.mojang.authlib.GameProfile;
import com.sk89q.worldedit.world.entity.EntityTypes;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeWorlds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.PortalInfo;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.common.util.ITeleporter;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.Set;

/**
 * Les flags d'environnement appliqués par un événement Forge. Chaque essai juge une case dans la région et une case
 * témoin hors d'elle : sans le témoin, un déclencheur qui ne fait rien passerait pour un refus.
 */
@GameTestHolder("erinium_roleplay")
@PrefixGameTestTemplate(false)
public final class WorldGameTests {

    private static final String TEMPLATE = "vide";
    private static final String BATCH = "monde";
    /** La région couvre x = 0 à 2 ; le témoin est à x = 4. */
    private static final BlockPos MIN = new BlockPos(0, 1, 0);
    private static final BlockPos MAX = new BlockPos(2, 4, 4);
    private static final BlockPos INSIDE = new BlockPos(1, 2, 2);
    private static final BlockPos OUTSIDE = new BlockPos(4, 2, 2);

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void liquidRulesAreOnByDefault(GameTestHelper helper) {
        var config = WorldGuard.getInstance().getPlatform().getGlobalStateManager()
                .get(ForgeWorlds.world(helper.getLevel()));
        helper.assertTrue(config.highFreqFlags, "high-frequency-flags coupe");
        helper.assertTrue(config.checkLiquidFlow, "protect-against-liquid-flow coupe");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void dragonAndWitherRespectTheirFlags(GameTestHelper helper) {
        helper.setBlock(INSIDE, Blocks.DIRT);
        helper.setBlock(OUTSIDE, Blocks.DIRT);
        ServerLevel level = helper.getLevel();
        try (RegionFixture fixture = RegionFixture.define(helper, "p2_boss", MIN, MAX)) {
            fixture.region().setFlag(Flags.ENDERDRAGON_BLOCK_DAMAGE, StateFlag.State.DENY);
            fixture.region().setFlag(Flags.WITHER_DAMAGE, StateFlag.State.DENY);
            for (var type : new EntityType<?>[] {EntityType.ENDER_DRAGON, EntityType.WITHER}) {
                var boss = (net.minecraft.world.entity.LivingEntity) type.create(level);
                helper.assertTrue(!ForgeHooks.canEntityDestroy(level, helper.absolutePos(INSIDE), boss),
                        type.toShortString() + " casse dans la region");
                helper.assertTrue(ForgeHooks.canEntityDestroy(level, helper.absolutePos(OUTSIDE), boss),
                        type.toShortString() + " refuse hors de la region");
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void endermanCannotPlaceInDenyRegion(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        try (RegionFixture fixture = RegionFixture.define(helper, "p2_pose", MIN, MAX)) {
            fixture.region().setFlag(Flags.ENDER_BUILD, StateFlag.State.DENY);
            Entity enderman = EntityType.ENDERMAN.create(level);
            helper.assertTrue(placeRefused(helper, enderman, INSIDE), "pose permise dans la region");
            helper.assertTrue(!placeRefused(helper, enderman, OUTSIDE), "pose refusee hors de la region");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void cropsDoNotGrowInDenyRegion(GameTestHelper helper) {
        for (BlockPos pos : new BlockPos[] {INSIDE, OUTSIDE}) {
            helper.setBlock(pos.below(), Blocks.FARMLAND);
            helper.setBlock(pos.north(), Blocks.GLOWSTONE);
        }
        RegionFixture fixture = RegionFixture.define(helper, "p2_culture", MIN, MAX);
        fixture.region().setFlag(Flags.CROP_GROWTH, StateFlag.State.DENY);
        // La lumière est mise à jour avec un tick de retard, et le blé se détache s'il est posé dans le noir.
        helper.runAfterDelay(5, () -> {
            try (fixture) {
                helper.setBlock(INSIDE, Blocks.WHEAT);
                helper.setBlock(OUTSIDE, Blocks.WHEAT);
                randomTicks(helper, INSIDE);
                randomTicks(helper, OUTSIDE);
                helper.assertTrue(age(helper, OUTSIDE) > 0, "le temoin n'a pas pousse");
                helper.assertTrue(age(helper, INSIDE) == 0, "le ble a pousse dans la region");
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void vinesDoNotGrowInDenyRegion(GameTestHelper helper) {
        helper.setBlock(INSIDE.below(), Blocks.DIRT);
        helper.setBlock(OUTSIDE.below(), Blocks.DIRT);
        helper.setBlock(INSIDE, Blocks.TWISTING_VINES);
        helper.setBlock(OUTSIDE, Blocks.TWISTING_VINES);
        try (RegionFixture fixture = RegionFixture.define(helper, "p2_liane", MIN, MAX)) {
            fixture.region().setFlag(Flags.VINE_GROWTH, StateFlag.State.DENY);
            randomTicks(helper, INSIDE);
            randomTicks(helper, OUTSIDE);
            helper.assertTrue(!helper.getBlockState(OUTSIDE.above()).isAir(), "le temoin n'a pas pousse");
            helper.assertBlockPresent(Blocks.AIR, INSIDE.above());
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void lavaDoesNotIgniteOrHardenInDenyRegion(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        try (RegionFixture fixture = RegionFixture.define(helper, "p2_lave", MIN, MAX)) {
            fixture.region().setFlag(Flags.LAVA_FIRE, StateFlag.State.DENY);
            fixture.region().setFlag(Flags.LAVA_HARDEN, StateFlag.State.DENY);
            helper.assertTrue(!ignition(helper, INSIDE).is(Blocks.FIRE), "la lave allume dans la region");
            helper.assertTrue(ignition(helper, OUTSIDE).is(Blocks.FIRE), "temoin : pas de feu hors region");
            for (BlockPos pos : new BlockPos[] {INSIDE, OUTSIDE}) {
                helper.setBlock(pos.below(), Blocks.STONE);
                helper.setBlock(pos, Blocks.LAVA);
                level.setBlockAndUpdate(helper.absolutePos(pos.north()), Blocks.WATER.defaultBlockState());
            }
            helper.assertBlockPresent(Blocks.OBSIDIAN, OUTSIDE);
            helper.assertBlockPresent(Blocks.LAVA, INSIDE);
            helper.setBlock(INSIDE.north(), Blocks.AIR);
            helper.setBlock(OUTSIDE.north(), Blocks.AIR);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void mobSpawningAndDenySpawnAreApplied(GameTestHelper helper) {
        try (RegionFixture fixture = RegionFixture.define(helper, "p2_apparition", MIN, MAX)) {
            fixture.region().setFlag(Flags.DENY_SPAWN, Set.of(EntityTypes.PIG));
            helper.assertTrue(!joins(helper, EntityType.PIG, INSIDE), "cochon apparu malgre deny-spawn");
            helper.assertTrue(joins(helper, EntityType.SHEEP, INSIDE), "mouton refuse par deny-spawn");
            fixture.region().setFlag(Flags.DENY_SPAWN, null);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void mobSpawningIsApplied(GameTestHelper helper) {
        try (RegionFixture fixture = RegionFixture.define(helper, "p2_sans_monstre", MIN, MAX)) {
            fixture.region().setFlag(Flags.MOB_SPAWNING, StateFlag.State.DENY);
            helper.assertTrue(!joins(helper, EntityType.ZOMBIE, INSIDE), "zombie apparu malgre mob-spawning");
            helper.assertTrue(joins(helper, EntityType.ZOMBIE, OUTSIDE), "temoin : zombie refuse hors region");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void lightningAndExperienceRespectTheirFlags(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        try (RegionFixture fixture = RegionFixture.define(helper, "p2_foudre", MIN, MAX)) {
            fixture.region().setFlag(Flags.LIGHTNING, StateFlag.State.DENY);
            fixture.region().setFlag(Flags.EXP_DROPS, StateFlag.State.DENY);
            helper.assertTrue(!joins(helper, EntityType.LIGHTNING_BOLT, INSIDE), "foudre tombee dans la region");
            helper.assertTrue(joins(helper, EntityType.LIGHTNING_BOLT, OUTSIDE), "temoin : foudre refusee dehors");
            Vec3 in = helper.absoluteVec(Vec3.atCenterOf(INSIDE));
            Vec3 out = helper.absoluteVec(Vec3.atCenterOf(OUTSIDE));
            helper.assertTrue(!level.addFreshEntity(new ExperienceOrb(level, in.x, in.y, in.z, 5)), "orbe dans la region");
            ExperienceOrb witness = new ExperienceOrb(level, out.x, out.y, out.z, 5);
            helper.assertTrue(level.addFreshEntity(witness), "temoin : orbe refuse dehors");
            witness.discard();
        }
        helper.succeed();
    }

    /** Le passage d'une dimension à l'autre rejoue l'événement d'apparition : il ne doit supprimer personne. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void travellingEntityIsKept(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerLevel nether = level.getServer().getLevel(Level.NETHER);
        try (RegionFixture fixture = RegionFixture.define(helper, "p2_voyage", MIN, MAX)) {
            fixture.region().setFlag(Flags.MOB_SPAWNING, StateFlag.State.DENY);
            Entity traveller = EntityType.PIG.create(nether);
            traveller.moveTo(0.5, 100, 0.5);
            nether.addFreshEntity(traveller);
            Vec3 arrival = helper.absoluteVec(Vec3.atBottomCenterOf(INSIDE));
            Entity arrived = traveller.changeDimension(level, at(arrival));
            helper.assertTrue(arrived != null && level.getEntity(arrived.getUUID()) != null, "le voyageur a disparu");
            arrived.discard();
        }
        helper.succeed();
    }

    /** {@code /tp} d'un monde à l'autre recrée l'entité sans annoncer de voyage : elle ne doit pas disparaître. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void commandTeleportedMobIsKept(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerLevel nether = level.getServer().getLevel(Level.NETHER);
        try (RegionFixture fixture = RegionFixture.define(helper, "p2_tp", MIN, MAX)) {
            Entity traveller = EntityType.PIG.create(nether);
            traveller.moveTo(0.5, 100, 0.5);
            nether.addFreshEntity(traveller);
            fixture.region().setFlag(Flags.MOB_SPAWNING, StateFlag.State.DENY);
            Vec3 arrival = helper.absoluteVec(Vec3.atBottomCenterOf(INSIDE));
            traveller.teleportTo(level, arrival.x, arrival.y, arrival.z, Set.of(), 0.0F, 0.0F);
            Entity arrived = level.getEntity(traveller.getUUID());
            helper.assertTrue(arrived != null, "le teleporte a disparu");
            arrived.discard();
        }
        helper.succeed();
    }

    /** La monture sauvée avec un joueur revient par le même chemin qu'une apparition : elle existait déjà. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void mountComesBackUnderMobSpawningDeny(GameTestHelper helper) {
        relogMounted(helper, "p2_monture", true);
    }

    /**
     * Au retour, le serveur remet le joueur en selle et détruit la monture si c'est refusé : un habitant qui n'est pas membre
     * de la région ne doit pas perdre la sienne.
     */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void strangerKeepsItsMountOnRelog(GameTestHelper helper) {
        relogMounted(helper, "p2_cavalier", false);
    }

    /** Déconnecte un cavalier dans une région, puis le reconnecte : il doit retrouver son cheval. */
    private static void relogMounted(GameTestHelper helper, String id, boolean member) {
        ServerLevel level = helper.getLevel();
        Entity horse = EntityType.HORSE.create(level);
        horse.moveTo(helper.absoluteVec(Vec3.atBottomCenterOf(INSIDE)));
        level.addFreshEntity(horse);
        RegionFixture fixture = null;
        try {
            GameProfile profile;
            try (SimulatedPlayer rider = SimulatedPlayer.join(helper, id, INSIDE)) {
                helper.assertTrue(rider.startRiding(horse, true), "le joueur ne monte pas");
                fixture = RegionFixture.define(helper, id, MIN, MAX);
                if (member) {
                    fixture.region().getMembers().addPlayer(rider.getUUID());
                    fixture.region().setFlag(Flags.MOB_SPAWNING, StateFlag.State.DENY);
                }
                profile = rider.getGameProfile();
            }
            helper.assertTrue(horse.isRemoved(), "la monture n'est pas partie avec le joueur");
            try (SimulatedPlayer rider = SimulatedPlayer.rejoin(helper, profile, INSIDE)) {
                Entity mount = rider.getVehicle();
                helper.assertTrue(mount != null && mount.getUUID().equals(horse.getUUID()), "monture perdue a la reconnexion");
                rider.stopRiding();
                mount.discard();
            }
        } finally {
            if (fixture != null) {
                fixture.close();
            }
        }
        helper.succeed();
    }

    private static ITeleporter at(Vec3 position) {
        return new ITeleporter() {
            @Override
            public PortalInfo getPortalInfo(Entity entity, ServerLevel destination,
                                            java.util.function.Function<ServerLevel, PortalInfo> vanilla) {
                return new PortalInfo(position, Vec3.ZERO, 0, 0);
            }
        };
    }

    private static boolean placeRefused(GameTestHelper helper, Entity entity, BlockPos relative) {
        ServerLevel level = helper.getLevel();
        BlockSnapshot snapshot = BlockSnapshot.create(level.dimension(), level, helper.absolutePos(relative));
        return ForgeEventFactory.onBlockPlace(entity, snapshot, Direction.UP);
    }

    private static BlockState ignition(GameTestHelper helper, BlockPos relative) {
        BlockPos pos = helper.absolutePos(relative);
        return ForgeEventFactory.fireFluidPlaceBlockEvent(helper.getLevel(), pos, pos, Blocks.FIRE.defaultBlockState());
    }

    private static boolean joins(GameTestHelper helper, EntityType<?> type, BlockPos relative) {
        Entity entity = type.create(helper.getLevel());
        entity.moveTo(helper.absoluteVec(Vec3.atBottomCenterOf(relative)));
        boolean added = helper.getLevel().addFreshEntity(entity);
        entity.discard();
        return added;
    }

    private static void randomTicks(GameTestHelper helper, BlockPos relative) {
        BlockPos pos = helper.absolutePos(relative);
        RandomSource random = RandomSource.create(42);
        for (int i = 0; i < 200; i++) {
            BlockState state = helper.getLevel().getBlockState(pos);
            state.randomTick(helper.getLevel(), pos, random);
        }
    }

    private static int age(GameTestHelper helper, BlockPos relative) {
        return helper.getBlockState(relative).getValue(CropBlock.AGE);
    }
}
