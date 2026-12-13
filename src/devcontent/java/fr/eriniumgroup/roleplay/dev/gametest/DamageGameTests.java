package fr.eriniumgroup.roleplay.dev.gametest;

import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import fr.eriniumgroup.roleplay.protection.logic.ProtectionGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Tilt;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import javax.annotation.Nullable;

/** Dégâts sans joueur, potions, fusées et blocs que l'on presse. La région couvre x = 0 à 2 ; x = 6 est le témoin. */
@GameTestHolder("erinium_roleplay")
@PrefixGameTestTemplate(false)
public final class DamageGameTests {

    private static final String TEMPLATE = "vide";
    private static final String BATCH = "sans-joueur";
    private static final BlockPos MIN = new BlockPos(0, 1, 0);
    private static final BlockPos MAX = new BlockPos(2, 4, 4);
    private static final BlockPos INSIDE = new BlockPos(1, 2, 2);
    private static final BlockPos OUTSIDE = new BlockPos(6, 2, 2);
    /** Une case hors région d'où vient l'attaque. */
    private static final BlockPos ATTACKER = new BlockPos(4, 2, 2);

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void outsideAttackersSpareAnimals(GameTestHelper helper) {
        try (RegionFixture region = region(helper, "attack", null)) {
            ServerLevel level = helper.getLevel();
            Mob zombie = spawn(helper, EntityType.ZOMBIE, ATTACKER);
            // Un animal par attaque : un animal blessé devient invulnérable un instant.
            Mob melee = spawn(helper, EntityType.COW, INSIDE);
            Mob shot = spawn(helper, EntityType.COW, INSIDE);
            Mob burst = spawn(helper, EntityType.COW, INSIDE);
            Mob outside = spawn(helper, EntityType.COW, OUTSIDE);
            boolean witness = outside.hurt(level.damageSources().mobAttack(zombie), 2.0F);
            boolean hit = melee.hurt(level.damageSources().mobAttack(zombie), 2.0F);
            Arrow arrow = arrow(helper, INSIDE, ATTACKER);
            boolean arrowHit = shot.hurt(level.damageSources().arrow(arrow, arrow), 2.0F);
            FireworkRocketEntity rocket = new FireworkRocketEntity(level, 0, 0, 0, ItemStack.EMPTY);
            ProtectionGuard.markOrigin(rocket, helper.absolutePos(ATTACKER));
            boolean rocketHit = burst.hurt(level.damageSources().fireworks(rocket, null), 2.0F);
            discard(zombie, melee, shot, burst, outside);
            helper.assertTrue(witness, "degats : le temoin n'a rien subi");
            helper.assertTrue(!hit, "un zombie du dehors blesse un animal de la region");
            helper.assertTrue(!arrowHit, "une fleche de distributeur du dehors blesse un animal de la region");
            helper.assertTrue(!rocketHit, "une fusee de distributeur du dehors blesse un animal de la region");
        }
        helper.succeed();
    }

    /** Garde-fou : ce qui est dans la région agit avec les droits de la région. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void insideAttackerStillHarms(GameTestHelper helper) {
        try (RegionFixture region = region(helper, "inattack", null)) {
            Mob zombie = spawn(helper, EntityType.ZOMBIE, new BlockPos(0, 2, 2));
            Mob cow = spawn(helper, EntityType.COW, new BlockPos(2, 2, 2));
            boolean hit = cow.hurt(helper.getLevel().damageSources().mobAttack(zombie), 2.0F);
            discard(zombie, cow);
            helper.assertTrue(hit, "un zombie de la region ne peut plus blesser");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void outsideProjectileSparesArmorStand(GameTestHelper helper) {
        try (RegionFixture region = region(helper, "stand", null)) {
            Mob unused = spawn(helper, EntityType.ZOMBIE, ATTACKER);
            ArmorStand inside = helper.spawn(EntityType.ARMOR_STAND, INSIDE);
            ArmorStand outside = helper.spawn(EntityType.ARMOR_STAND, OUTSIDE);
            ProjectileImpactEvent.ImpactResult witness = ForgeEventFactory.onProjectileImpactResult(
                    arrow(helper, OUTSIDE, ATTACKER), new EntityHitResult(outside));
            ProjectileImpactEvent.ImpactResult hit = ForgeEventFactory.onProjectileImpactResult(
                    arrow(helper, INSIDE, ATTACKER), new EntityHitResult(inside));
            unused.discard();
            inside.discard();
            outside.discard();
            helper.assertTrue(witness == ProjectileImpactEvent.ImpactResult.DEFAULT, "porte-armure : temoin arrete");
            helper.assertTrue(hit == ProjectileImpactEvent.ImpactResult.SKIP_ENTITY,
                    "un projectile du dehors touche un porte-armure de la region");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void fireworkDamageDenyProtects(GameTestHelper helper) {
        try (RegionFixture region = region(helper, "firework", Flags.FIREWORK_DAMAGE)) {
            ServerLevel level = helper.getLevel();
            Mob inside = spawn(helper, EntityType.ZOMBIE, INSIDE);
            Mob outside = spawn(helper, EntityType.ZOMBIE, OUTSIDE);
            FireworkRocketEntity rocket = new FireworkRocketEntity(level, 0, 0, 0, ItemStack.EMPTY);
            boolean witness = outside.hurt(level.damageSources().fireworks(rocket, null), 2.0F);
            boolean hit = inside.hurt(level.damageSources().fireworks(rocket, null), 2.0F);
            discard(inside, outside);
            helper.assertTrue(witness, "fusee : le temoin n'a rien subi");
            helper.assertTrue(!hit, "firework-damage : degats dans la region");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void potionSplashDenyProtects(GameTestHelper helper) {
        RegionFixture region = region(helper, "splash", Flags.POTION_SPLASH);
        Mob inside = spawn(helper, EntityType.COW, INSIDE);
        Mob outside = spawn(helper, EntityType.COW, OUTSIDE);
        splash(helper, INSIDE);
        splash(helper, OUTSIDE);
        helper.runAfterDelay(15, () -> {
            try (region) {
                float kept = inside.getHealth();
                float hurt = outside.getHealth();
                discard(inside, outside);
                helper.assertTrue(hurt < outside.getMaxHealth(), "potion : le temoin n'a rien subi");
                helper.assertTrue(kept == inside.getMaxHealth(), "potion-splash : effet dans la region");
                helper.succeed();
            }
        });
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void potionSplashDenyStopsCloud(GameTestHelper helper) {
        try (RegionFixture region = region(helper, "cloud", Flags.POTION_SPLASH)) {
            AreaEffectCloud inside = cloud(helper, INSIDE);
            AreaEffectCloud outside = cloud(helper, OUTSIDE);
            boolean refused = !helper.getLevel().addFreshEntity(inside);
            boolean witness = helper.getLevel().addFreshEntity(outside);
            inside.discard();
            outside.discard();
            helper.assertTrue(witness, "nuage : le temoin n'est pas apparu");
            helper.assertTrue(refused, "potion-splash : nuage apparu dans la region");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void useDenyStopsPlateAndTripwire(GameTestHelper helper) {
        try (RegionFixture region = region(helper, "plate", Flags.USE)) {
            for (Block block : new Block[] {Blocks.OAK_PRESSURE_PLATE, Blocks.TRIPWIRE}) {
                helper.assertTrue(pressed(helper, OUTSIDE, block), block + " : le temoin n'est pas presse");
                helper.assertTrue(!pressed(helper, INSIDE, block), "use : " + block + " presse dans la region");
            }
        }
        helper.succeed();
    }

    /** Garde-fou : sans flag, une créature de la région presse sa plaque. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void insideCreatureStillPresses(GameTestHelper helper) {
        try (RegionFixture region = region(helper, "inplate", null)) {
            helper.assertTrue(pressed(helper, INSIDE, Blocks.OAK_PRESSURE_PLATE), "plaque refusee a la region");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void useDripleafDenyHoldsTheLeaf(GameTestHelper helper) {
        try (RegionFixture region = region(helper, "dripleaf", Flags.USE_DRIPLEAF)) {
            helper.assertTrue(tilted(helper, OUTSIDE), "feuille : le temoin n'a pas bascule");
            helper.assertTrue(!tilted(helper, INSIDE), "use-dripleaf : la feuille a bascule dans la region");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void trampleDenyKeepsTurtleEggs(GameTestHelper helper) {
        try (RegionFixture region = region(helper, "egg", Flags.TRAMPLE_BLOCKS)) {
            helper.assertTrue(crushed(helper, OUTSIDE), "oeuf : le temoin a tenu");
            helper.assertTrue(!crushed(helper, INSIDE), "block-trampling : oeuf ecrase dans la region");
        }
        helper.succeed();
    }

    private static RegionFixture region(GameTestHelper helper, String id, @Nullable StateFlag denied) {
        RegionFixture region = RegionFixture.define(helper, id, MIN, MAX);
        if (denied != null) {
            region.region().setFlag(denied, StateFlag.State.DENY);
        }
        for (BlockPos floor : BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(7, 1, 4))) {
            helper.setBlock(floor, Blocks.STONE);
        }
        return region;
    }

    private static <T extends Mob> T spawn(GameTestHelper helper, EntityType<T> type, BlockPos pos) {
        return helper.spawnWithNoFreeWill(type, pos);
    }

    private static void discard(LivingEntity... entities) {
        for (LivingEntity entity : entities) {
            entity.discard();
        }
    }

    /** Une flèche à cet endroit, lancée par un distributeur placé en {@code origin}. */
    private static Arrow arrow(GameTestHelper helper, BlockPos at, BlockPos origin) {
        Vec3 pos = helper.absoluteVec(Vec3.atCenterOf(at));
        Arrow arrow = new Arrow(helper.getLevel(), pos.x, pos.y, pos.z);
        ProtectionGuard.markOrigin(arrow, helper.absolutePos(origin));
        return arrow;
    }

    private static void splash(GameTestHelper helper, BlockPos at) {
        Vec3 pos = helper.absoluteVec(Vec3.atBottomCenterOf(at).add(0, 2, 0));
        ThrownPotion potion = new ThrownPotion(helper.getLevel(), pos.x, pos.y, pos.z);
        potion.setItem(PotionUtils.setPotion(new ItemStack(Items.SPLASH_POTION), Potions.STRONG_HARMING));
        potion.setDeltaMovement(0, -0.5, 0);
        helper.getLevel().addFreshEntity(potion);
    }

    private static AreaEffectCloud cloud(GameTestHelper helper, BlockPos at) {
        Vec3 pos = helper.absoluteVec(Vec3.atBottomCenterOf(at));
        AreaEffectCloud cloud = new AreaEffectCloud(helper.getLevel(), pos.x, pos.y, pos.z);
        cloud.addEffect(new MobEffectInstance(MobEffects.HARM));
        return cloud;
    }

    private static boolean pressed(GameTestHelper helper, BlockPos at, Block block) {
        helper.setBlock(at, block);
        Mob pig = spawn(helper, EntityType.PIG, at);
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(at);
        level.getBlockState(pos).entityInside(level, pos, pig);
        BlockState after = level.getBlockState(pos);
        pig.discard();
        helper.setBlock(at, Blocks.AIR);
        return after.getValue(BlockStateProperties.POWERED);
    }

    private static boolean tilted(GameTestHelper helper, BlockPos at) {
        helper.setBlock(at, Blocks.BIG_DRIPLEAF);
        Mob pig = spawn(helper, EntityType.PIG, at);
        Vec3 top = helper.absoluteVec(Vec3.atBottomCenterOf(at).add(0, 0.9375, 0));
        pig.setPos(top.x, top.y, top.z);
        pig.setOnGround(true);
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(at);
        level.getBlockState(pos).entityInside(level, pos, pig);
        boolean tilted = level.getBlockState(pos).getValue(BlockStateProperties.TILT) != Tilt.NONE;
        pig.discard();
        helper.setBlock(at, Blocks.AIR);
        return tilted;
    }

    /** Un cochon retombe cent fois sur un œuf : un sur trois le casse. */
    private static boolean crushed(GameTestHelper helper, BlockPos at) {
        helper.setBlock(at, Blocks.TURTLE_EGG);
        Mob pig = spawn(helper, EntityType.PIG, at.above());
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(at);
        for (int i = 0; i < 100 && level.getBlockState(pos).is(Blocks.TURTLE_EGG); i++) {
            BlockState state = level.getBlockState(pos);
            state.getBlock().fallOn(level, state, pos, pig, 1.0F);
        }
        boolean gone = !level.getBlockState(pos).is(Blocks.TURTLE_EGG);
        pig.discard();
        helper.setBlock(at, Blocks.AIR);
        return gone;
    }
}
