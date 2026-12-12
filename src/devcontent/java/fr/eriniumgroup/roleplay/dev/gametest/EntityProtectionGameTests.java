package fr.eriniumgroup.roleplay.dev.gametest;

import net.minecraft.world.entity.animal.horse.Donkey;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.LivingEntity;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Combat, entites, objets et pistons. Les degats contre un joueur sont poses a la porte d'entree de Forge
 * ({@code ForgeHooks.onPlayerAttack}) : un joueur fictif qui ne tique jamais reste invulnerable a l'apparition et ne
 * l'atteindrait pas par {@code hurt}.
 */
@GameTestHolder("erinium_roleplay")
@PrefixGameTestTemplate(false)
public final class EntityProtectionGameTests {

    private static final String TEMPLATE = "vide";
    private static final BlockPos FLOOR = new BlockPos(2, 1, 2);
    private static final BlockPos ABOVE = FLOOR.above();
    private static final BlockPos MIN = new BlockPos(0, 1, 0);
    private static final BlockPos MAX = new BlockPos(4, 4, 4);

    @GameTest(template = TEMPLATE)
    public static void pvpDenyBlocksDirectHit(GameTestHelper helper) {
        FakePlayer attacker = player(helper, "T8Frappeur", ABOVE);
        FakePlayer victim = player(helper, "T8Frappe", ABOVE);
        try (RegionFixture fixture = RegionFixture.define(helper, "t8_pvp", MIN, MAX)) {
            // Membres tous les deux : seul le flag refuse le combat.
            fixture.region().getMembers().addPlayer(attacker.getUUID());
            fixture.region().getMembers().addPlayer(victim.getUUID());
            DamageSource hit = helper.getLevel().damageSources().playerAttack(attacker);
            helper.assertTrue(ForgeHooks.onPlayerAttack(victim, hit, 4), "PvP refuse sans flag");

            fixture.region().setFlag(Flags.PVP, StateFlag.State.DENY);
            helper.assertTrue(!ForgeHooks.onPlayerAttack(victim, hit, 4), "coup porte malgre pvp deny");
            helper.assertTrue(!ForgeHooks.onPlayerAttackTarget(attacker, victim), "attaque partie malgre pvp deny");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void pvpDenyBlocksArrowFromOutside(GameTestHelper helper) {
        FakePlayer shooter = player(helper, "T8Tireur", new BlockPos(4, 2, 2));
        FakePlayer victim = player(helper, "T8Cible", new BlockPos(0, 2, 2));
        Arrow arrow = new Arrow(helper.getLevel(), shooter);
        DamageSource fromOutside = helper.getLevel().damageSources().arrow(arrow, shooter);
        try (RegionFixture fixture = RegionFixture.define(helper, "t8_fleche", MIN, new BlockPos(1, 4, 4))) {
            fixture.region().setFlag(Flags.PVP, StateFlag.State.DENY);
            helper.assertTrue(!ForgeHooks.onPlayerAttack(victim, fromOutside, 4), "fleche recue dans la zone");

            // Et dans l'autre sens : on ne tire pas non plus depuis la zone.
            DamageSource fromInside = helper.getLevel().damageSources().arrow(arrow, victim);
            helper.assertTrue(!ForgeHooks.onPlayerAttack(shooter, fromInside, 4), "fleche partie de la zone");
        }
        helper.succeed();
    }

    /** Le familier d'un joueur est ce joueur : pvp deny vaut aussi pour ses morsures. */
    @GameTest(template = TEMPLATE)
    public static void petObeysPvpDeny(GameTestHelper helper) {
        FakePlayer master = player(helper, "F_Maitre", ABOVE);
        FakePlayer victim = player(helper, "F_Mordu", ABOVE);
        // Les joueurs fictifs ne sont pas dans la liste du niveau : le proprietaire est donne directement.
        Wolf wolf = new Wolf(EntityType.WOLF, helper.getLevel()) {
            @Override
            public LivingEntity getOwner() {
                return master;
            }
        };
        wolf.setTame(true);
        DamageSource bite = helper.getLevel().damageSources().mobAttack(wolf);
        try (RegionFixture fixture = RegionFixture.define(helper, "f_loup", MIN, MAX)) {
            fixture.region().getMembers().addPlayer(master.getUUID());
            fixture.region().getMembers().addPlayer(victim.getUUID());
            helper.assertTrue(ForgeHooks.onPlayerAttack(victim, bite, 4), "morsure refusee sans flag");
            fixture.region().setFlag(Flags.PVP, StateFlag.State.DENY);
            helper.assertTrue(!ForgeHooks.onPlayerAttack(victim, bite, 4), "morsure malgre pvp deny");
        }
        helper.succeed();
    }

    /** Accroupi sur un animal apprivoise : c'est son coffre qu'on ouvre. */
    @GameTest(template = TEMPLATE)
    public static void strangerCannotLootTamedDonkey(GameTestHelper helper) {
        helper.setBlock(FLOOR, Blocks.STONE);
        Donkey donkey = helper.spawnWithNoFreeWill(EntityType.DONKEY, ABOVE);
        donkey.setTamed(true);
        FakePlayer stranger = player(helper, "F_Voleur", ABOVE);
        try (RegionFixture fixture = RegionFixture.define(helper, "f_ane", MIN, MAX)) {
            helper.assertTrue(ForgeHooks.onInteractEntity(stranger, donkey, InteractionHand.MAIN_HAND) != null,
                    "clic sur l'animal d'autrui permis");
            fixture.region().setFlag(Flags.RIDE, StateFlag.State.ALLOW);
            helper.assertTrue(ForgeHooks.onInteractEntity(stranger, donkey, InteractionHand.MAIN_HAND) == null,
                    "monter refuse malgre ride allow");
            stranger.setShiftKeyDown(true);
            helper.assertTrue(ForgeHooks.onInteractEntity(stranger, donkey, InteractionHand.MAIN_HAND) != null,
                    "coffre de l'animal ouvert");
        }
        donkey.discard();
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void mobDamageDeny(GameTestHelper helper) {
        FakePlayer victim = player(helper, "T8Proie", ABOVE);
        Zombie zombie = EntityType.ZOMBIE.create(helper.getLevel());
        DamageSource bite = helper.getLevel().damageSources().mobAttack(zombie);
        try (RegionFixture fixture = RegionFixture.define(helper, "t8_monstre", MIN, MAX)) {
            helper.assertTrue(ForgeHooks.onPlayerAttack(victim, bite, 4), "monstre refuse sans flag");
            fixture.region().setFlag(Flags.MOB_DAMAGE, StateFlag.State.DENY);
            helper.assertTrue(!ForgeHooks.onPlayerAttack(victim, bite, 4), "morsure malgre mob-damage deny");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void strangerCannotHurtAnimal(GameTestHelper helper) {
        helper.setBlock(FLOOR, Blocks.STONE);
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, ABOVE);
        FakePlayer stranger = player(helper, "T8Boucher", ABOVE);
        try (RegionFixture fixture = RegionFixture.define(helper, "t8_animal", MIN, MAX)) {
            stranger.attack(pig);
            helper.assertTrue(pig.getHealth() == pig.getMaxHealth(), "animal blesse : " + pig.getHealth());
            pig.hurt(helper.getLevel().damageSources().arrow(new Arrow(helper.getLevel(), stranger), stranger), 3);
            helper.assertTrue(pig.getHealth() == pig.getMaxHealth(), "animal blesse par une fleche : " + pig.getHealth());

            fixture.region().getMembers().addPlayer(stranger.getUUID());
            stranger.attack(pig);
            helper.assertTrue(pig.getHealth() < pig.getMaxHealth(), "un membre doit pouvoir frapper");
        }
        pig.discard();
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void strangerCannotRotateItemFrame(GameTestHelper helper) {
        helper.setBlock(FLOOR, Blocks.STONE);
        ItemFrame frame = new ItemFrame(helper.getLevel(), helper.absolutePos(ABOVE), Direction.UP);
        frame.setItem(new ItemStack(Items.DIAMOND), false);
        helper.getLevel().addFreshEntity(frame);
        FakePlayer stranger = player(helper, "T8Curieux", ABOVE);
        try (RegionFixture ignored = RegionFixture.define(helper, "t8_cadre", MIN, MAX)) {
            stranger.interactOn(frame, InteractionHand.MAIN_HAND);
            helper.assertTrue(frame.getRotation() == 0, "cadre tourne : " + frame.getRotation());
            stranger.attack(frame);
            helper.assertTrue(frame.getItem().is(Items.DIAMOND), "objet du cadre arrache");
        }
        frame.discard();
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void strangerCannotBreakOrRideBoat(GameTestHelper helper) {
        helper.setBlock(FLOOR, Blocks.STONE);
        Boat boat = helper.spawn(EntityType.BOAT, ABOVE);
        FakePlayer stranger = player(helper, "T8Marin", ABOVE);
        try (RegionFixture ignored = RegionFixture.define(helper, "t8_bateau", MIN, MAX)) {
            stranger.attack(boat);
            helper.assertTrue(boat.getDamage() == 0, "bateau abime : " + boat.getDamage());
            helper.assertTrue(!stranger.startRiding(boat), "monte dans le bateau");
        }
        boat.discard();
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void arrowCannotBreakArmorStand(GameTestHelper helper) {
        helper.setBlock(FLOOR, Blocks.STONE);
        ArmorStand stand = helper.spawn(EntityType.ARMOR_STAND, ABOVE);
        FakePlayer stranger = player(helper, "T8Archer", new BlockPos(0, 2, 2));
        Arrow arrow = new Arrow(helper.getLevel(), stranger);
        Vec3 from = helper.absoluteVec(new Vec3(0.5, 3.0, 2.5));
        arrow.setPos(from);
        arrow.shoot(1, 0, 0, 1.2f, 0);
        RegionFixture fixture = RegionFixture.define(helper, "t8_mannequin", MIN, MAX);
        helper.getLevel().addFreshEntity(arrow);
        helper.runAfterDelay(10, () -> {
            try (fixture) {
                helper.assertTrue(stand.isAlive(), "porte-armure detruit par une fleche");
            }
            arrow.discard();
            stand.discard();
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void strangerCannotSleep(GameTestHelper helper) {
        helper.setBlock(ABOVE, Blocks.RED_BED.defaultBlockState());
        helper.setBlock(ABOVE.north(), Blocks.RED_BED.defaultBlockState().setValue(BedBlock.PART, BedPart.HEAD));
        FakePlayer stranger = player(helper, "T8Dormeur", ABOVE);
        try (RegionFixture ignored = RegionFixture.define(helper, "t8_lit", MIN, MAX)) {
            Player.BedSleepingProblem problem = stranger.startSleepInBed(helper.absolutePos(ABOVE)).left().orElse(null);
            helper.assertTrue(problem == Player.BedSleepingProblem.OTHER_PROBLEM, "sommeil : " + problem);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void itemDropDenyKeepsItem(GameTestHelper helper) {
        FakePlayer stranger = player(helper, "T8Jeteur", ABOVE);
        stranger.getInventory().selected = 0;
        stranger.getInventory().setItem(0, new ItemStack(Items.COBBLESTONE, 5));
        try (RegionFixture fixture = RegionFixture.define(helper, "t8_jet", MIN, MAX)) {
            fixture.region().setFlag(Flags.ITEM_DROP, StateFlag.State.DENY);
            stranger.drop(true);
            int kept = stranger.getInventory().countItem(Items.COBBLESTONE);
            helper.assertTrue(kept == 5, "objets gardes : " + kept);
            // Rendu a l'inventaire ne doit pas vouloir dire duplique.
            boolean dropped = !helper.getLevel().getEntitiesOfClass(ItemEntity.class, stranger.getBoundingBox().inflate(1.5),
                    entity -> entity.getItem().is(Items.COBBLESTONE)).isEmpty();
            helper.assertTrue(!dropped, "objet jete dans le monde");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void itemPickupDeny(GameTestHelper helper) {
        helper.setBlock(FLOOR, Blocks.STONE);
        Vec3 spot = helper.absoluteVec(new Vec3(2.5, 2, 2.5));
        ItemEntity item = new ItemEntity(helper.getLevel(), spot.x, spot.y, spot.z, new ItemStack(Items.DIAMOND));
        ExperienceOrb orb = new ExperienceOrb(helper.getLevel(), spot.x, spot.y, spot.z, 3);
        helper.getLevel().addFreshEntity(item);
        helper.getLevel().addFreshEntity(orb);
        FakePlayer stranger = player(helper, "T8Ramasseur", ABOVE);
        try (RegionFixture fixture = RegionFixture.define(helper, "t8_ramasse", MIN, MAX)) {
            fixture.region().setFlag(Flags.ITEM_PICKUP, StateFlag.State.DENY);
            item.playerTouch(stranger);
            orb.playerTouch(stranger);
            helper.assertTrue(item.isAlive() && stranger.getInventory().countItem(Items.DIAMOND) == 0, "objet ramasse");
            helper.assertTrue(orb.isAlive(), "experience ramassee");
        }
        item.discard();
        orb.discard();
        helper.succeed();
    }

    /** Deux pistons pareils : celui qui pousse vers la zone est arrete, l'autre, a cote, fonctionne. */
    @GameTest(template = TEMPLATE)
    public static void pistonCannotPushIntoRegion(GameTestHelper helper) {
        RegionFixture fixture = RegionFixture.define(helper, "t8_piston", new BlockPos(3, 1, 1), new BlockPos(4, 4, 3));
        buildPiston(helper, 2);
        buildPiston(helper, 4);
        helper.runAfterDelay(10, () -> {
            try (fixture) {
                helper.assertBlockPresent(Blocks.STONE, new BlockPos(2, 1, 2));
                helper.assertBlockPresent(Blocks.AIR, new BlockPos(3, 1, 2));
                helper.assertBlockPresent(Blocks.STONE, new BlockPos(3, 1, 4));
            }
            helper.succeed();
        });
    }

    private static void buildPiston(GameTestHelper helper, int z) {
        helper.setBlock(new BlockPos(2, 1, z), Blocks.STONE);
        helper.setBlock(new BlockPos(1, 1, z), Blocks.PISTON.defaultBlockState()
                .setValue(PistonBaseBlock.FACING, Direction.EAST));
        helper.setBlock(new BlockPos(0, 1, z), Blocks.REDSTONE_BLOCK);
    }

    /** Un etranger en survie, vulnerable (les joueurs fictifs de Forge ne le sont pas), debout sur la case donnee. */
    private static FakePlayer player(GameTestHelper helper, String name, BlockPos relative) {
        FakePlayer player = GameTestPlayers.stranger(helper, name);
        player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        BlockPos pos = helper.absolutePos(relative);
        player.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        return player;
    }
}
