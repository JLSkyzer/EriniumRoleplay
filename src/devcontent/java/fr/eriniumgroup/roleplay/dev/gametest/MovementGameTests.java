package fr.eriniumgroup.roleplay.dev.gametest;

import com.sk89q.worldedit.util.Location;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeWorlds;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.Set;

/** Entrées, sorties et téléportations. La région couvre x = 0 à 2. */
@GameTestHolder("erinium_roleplay")
@PrefixGameTestTemplate(false)
public final class MovementGameTests {

    private static final String TEMPLATE = "vide";
    private static final String BATCH = "deplacement";
    private static final BlockPos MIN = new BlockPos(0, 1, 0);
    private static final BlockPos MAX = new BlockPos(2, 4, 4);
    private static final BlockPos INSIDE = new BlockPos(1, 2, 2);
    private static final BlockPos OUTSIDE = new BlockPos(4, 2, 2);

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void entryDenySendsAWalkerBack(GameTestHelper helper) {
        RegionFixture region = region(helper, "walkin");
        region.region().setFlag(Flags.ENTRY, StateFlag.State.DENY);
        region.region().setFlag(Flags.ENTRY_DENY_MESSAGE, "halte-la");
        SimulatedPlayer stranger = SimulatedPlayer.join(helper, "walk_no", OUTSIDE);
        SimulatedPlayer member = SimulatedPlayer.join(helper, "walk_yes", OUTSIDE);
        region.region().getMembers().addPlayer(member.getUUID());
        helper.runAfterDelay(2, () -> {
            walk(helper, stranger, INSIDE);
            walk(helper, member, INSIDE);
        });
        helper.runAfterDelay(6, () -> {
            try (region; stranger; member) {
                helper.assertTrue(isAt(helper, member, INSIDE), "entry : un membre est refuse");
                helper.assertTrue(isAt(helper, stranger, OUTSIDE), "entry : un passant est entre a pied");
                helper.assertTrue(heard(stranger, "halte-la"), "entry : pas de message");
                helper.succeed();
            }
        });
    }

    /** Sans message du staff, le refus d'entrer est une clé que le client traduit. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void theDefaultEntryRefusalIsATranslationKey(GameTestHelper helper) {
        RegionFixture region = region(helper, "keyin");
        region.region().setFlag(Flags.ENTRY, StateFlag.State.DENY);
        SimulatedPlayer stranger = SimulatedPlayer.join(helper, "key_no", OUTSIDE);
        helper.runAfterDelay(2, () -> walk(helper, stranger, INSIDE));
        helper.runAfterDelay(6, () -> {
            try (region; stranger) {
                helper.assertTrue(Heard.keys(stranger, "protection.deny.entry"), "entry : pas la cle par defaut");
                helper.succeed();
            }
        });
    }

    /** {@code /tp} dans la région : ramené une fois, sans ping-pong. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void entryDenySendsATeleportBackOnce(GameTestHelper helper) {
        RegionFixture region = region(helper, "tpin");
        region.region().setFlag(Flags.ENTRY, StateFlag.State.DENY);
        SimulatedPlayer player = SimulatedPlayer.join(helper, "tp_no", OUTSIDE);
        helper.runAfterDelay(2, () -> teleport(helper, player, INSIDE));
        int[] positions = new int[1];
        helper.runAfterDelay(6, () -> positions[0] = player.received(ClientboundPlayerPositionPacket.class).size());
        helper.runAfterDelay(20, () -> {
            try (region; player) {
                helper.assertTrue(isAt(helper, player, OUTSIDE), "entry : entre par teleportation");
                helper.assertTrue(player.received(ClientboundPlayerPositionPacket.class).size() == positions[0],
                        "entry : ramene en boucle");
                helper.succeed();
            }
        });
    }

    /** Sortir à pied est refusé ; se téléporter dehors reste permis ({@code exit-via-teleport} non posé). */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void exitDenyHoldsAWalkerButNotATeleport(GameTestHelper helper) {
        RegionFixture region = region(helper, "walkout");
        region.region().setFlag(Flags.EXIT, StateFlag.State.DENY);
        SimulatedPlayer player = SimulatedPlayer.join(helper, "exit_no", INSIDE);
        boolean[] held = new boolean[1];
        helper.runAfterDelay(2, () -> walk(helper, player, OUTSIDE));
        helper.runAfterDelay(6, () -> {
            held[0] = isAt(helper, player, INSIDE);
            teleport(helper, player, OUTSIDE);
        });
        helper.runAfterDelay(10, () -> {
            try (region; player) {
                helper.assertTrue(held[0], "exit : sorti a pied");
                helper.assertTrue(isAt(helper, player, OUTSIDE), "exit : teleportation refusee sans exit-via-teleport deny");
                helper.succeed();
            }
        });
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void exitDenyFollowsAChangeOfDimension(GameTestHelper helper) {
        RegionFixture region = region(helper, "dimout");
        region.region().setFlag(Flags.EXIT, StateFlag.State.DENY);
        region.region().setFlag(Flags.EXIT_VIA_TELEPORT, StateFlag.State.DENY);
        ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
        helper.assertTrue(nether != null, "pas de nether sur ce serveur");
        SimulatedPlayer player = SimulatedPlayer.join(helper, "dim_no", INSIDE);
        helper.runAfterDelay(2, () -> {
            Vec3 at = player.position();
            player.teleportTo(nether, at.x, at.y, at.z, 0.0F, 0.0F);
        });
        helper.runAfterDelay(8, () -> {
            try (region; player) {
                helper.assertTrue(player.level() == helper.getLevel() && isAt(helper, player, INSIDE),
                        "exit : sorti par changement de dimension");
                helper.succeed();
            }
        });
    }

    /** À bord d'une barque : joueur, barque et bête reviennent ensemble. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void entryDenySendsARiderBackWithItsBoat(GameTestHelper helper) {
        RegionFixture region = region(helper, "rider");
        region.region().setFlag(Flags.ENTRY, StateFlag.State.DENY);
        Boat boat = helper.spawn(EntityType.BOAT, OUTSIDE);
        Pig pig = helper.spawn(EntityType.PIG, OUTSIDE);
        SimulatedPlayer player = SimulatedPlayer.join(helper, "ride_no", OUTSIDE);
        helper.assertTrue(player.startRiding(boat, true) && pig.startRiding(boat, true), "barque : personne a bord");
        helper.runAfterDelay(2, () -> {
            Vec3 to = center(helper, INSIDE);
            boat.teleportTo(to.x, to.y, to.z);
        });
        helper.runAfterDelay(8, () -> {
            try (region; player) {
                helper.assertTrue(!player.isPassenger() && outOfRegion(helper, player), "entry : entre en barque");
                helper.assertTrue(outOfRegion(helper, boat), "entry : la barque est restee");
                helper.assertTrue(pig.isAlive() && outOfRegion(helper, pig), "entry : le passager est perdu");
                helper.succeed();
            }
        });
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void entryDenyRefusesMounting(GameTestHelper helper) {
        RegionFixture region = region(helper, "mountin");
        region.region().setFlag(Flags.ENTRY, StateFlag.State.DENY);
        // Le droit de monter est donné : seul le refus d'entrer peut arrêter le geste.
        region.region().setFlag(Flags.RIDE, StateFlag.State.ALLOW);
        Boat boat = helper.spawn(EntityType.BOAT, INSIDE);
        try (region; SimulatedPlayer member = SimulatedPlayer.join(helper, "mount_yes", OUTSIDE);
             SimulatedPlayer stranger = SimulatedPlayer.join(helper, "mount_no", OUTSIDE)) {
            region.region().getMembers().addPlayer(member.getUUID());
            boolean witness = member.startRiding(boat);
            member.stopRiding();
            boolean mounted = stranger.startRiding(boat);
            helper.assertTrue(witness, "monture : le temoin ne monte pas");
            helper.assertTrue(!mounted, "entry : monte dans une barque de la region");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void pearlAndChorusDenyStopTheJump(GameTestHelper helper) {
        try (RegionFixture region = region(helper, "jumps");
             SimulatedPlayer outside = SimulatedPlayer.join(helper, "jump_out", OUTSIDE);
             SimulatedPlayer inside = SimulatedPlayer.join(helper, "jump_in", INSIDE)) {
            region.region().setFlag(Flags.ENDERPEARL, StateFlag.State.DENY);
            region.region().setFlag(Flags.CHORUS_TELEPORT, StateFlag.State.DENY);
            Vec3 in = center(helper, INSIDE);
            Vec3 out = center(helper, OUTSIDE);
            helper.assertTrue(!pearl(helper, outside, out), "perle : le temoin est arrete");
            helper.assertTrue(pearl(helper, outside, in), "enderpearl : arrivee dans la region");
            helper.assertTrue(pearl(helper, inside, out), "enderpearl : depart de la region");
            helper.assertTrue(ForgeEventFactory.onChorusFruitTeleport(outside, in.x, in.y, in.z).isCanceled(),
                    "chorus-fruit-teleport : arrivee dans la region");
        }
        helper.succeed();
    }

    /** Qui meurt dans la région d'un membre réapparaît au point {@code spawn} ; les autres non. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void spawnFlagDecidesWhereAMemberRespawns(GameTestHelper helper) {
        RegionFixture region = region(helper, "respawn");
        Vec3 point = center(helper, new BlockPos(4, 2, 4));
        region.region().setFlag(Flags.SPAWN_LOC,
                new Location(ForgeWorlds.world(helper.getLevel()), point.x, point.y, point.z));
        SimulatedPlayer member = SimulatedPlayer.join(helper, "die_member", INSIDE);
        SimulatedPlayer stranger = SimulatedPlayer.join(helper, "die_stranger", INSIDE);
        region.region().getMembers().addPlayer(member.getUUID());
        helper.runAfterDelay(2, () -> {
            try (region; member; stranger) {
                member.die(helper.getLevel().damageSources().genericKill());
                stranger.die(helper.getLevel().damageSources().genericKill());
                ServerPlayer back = member.reviveAsNewPlayer();
                ServerPlayer other = stranger.reviveAsNewPlayer();
                helper.assertTrue(other.position().distanceToSqr(point) > 1.0, "spawn : applique a un passant");
                helper.assertTrue(back.position().distanceToSqr(point) < 0.01, "spawn : ignore a la reapparition");
                helper.succeed();
            }
        });
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void greetingAndNotifyOnEntry(GameTestHelper helper) {
        RegionFixture region = region(helper, "greet");
        region.region().setFlag(Flags.GREET_MESSAGE, "bienvenue-ici");
        region.region().setFlag(Flags.NOTIFY_ENTER, true);
        SimulatedPlayer watcher = SimulatedPlayer.join(helper, "greet_op", OUTSIDE, 2);
        SimulatedPlayer walker = SimulatedPlayer.join(helper, "greet_walk", OUTSIDE);
        helper.runAfterDelay(2, () -> walk(helper, walker, INSIDE));
        helper.runAfterDelay(6, () -> {
            try (region; watcher; walker) {
                helper.assertTrue(heard(walker, "bienvenue-ici"), "greeting : rien a l'entree");
                helper.assertTrue(heard(watcher, "greet_walk"), "notify-enter : operateur non prevenu");
                helper.succeed();
            }
        });
    }

    /** Entrer et se déconnecter dans le même tick ne laisse pas dormir dans la région. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void entryDenyHoldsAtLogout(GameTestHelper helper) {
        try (RegionFixture region = region(helper, "quitin");
             SimulatedPlayer player = SimulatedPlayer.join(helper, "quit_no", OUTSIDE)) {
            region.region().setFlag(Flags.ENTRY, StateFlag.State.DENY);
            walk(helper, player, INSIDE);
            player.close();
            helper.assertTrue(isAt(helper, player, OUTSIDE), "entry : deconnexion gardee dans la region");
        }
        helper.succeed();
    }

    /** Un pas, sans téléportation : la position change, rien d'autre. */
    private static void walk(GameTestHelper helper, ServerPlayer player, BlockPos to) {
        Vec3 at = center(helper, to);
        player.setPos(at.x, at.y, at.z);
    }

    private static void teleport(GameTestHelper helper, ServerPlayer player, BlockPos to) {
        Vec3 at = center(helper, to);
        player.teleportTo(helper.getLevel(), at.x, at.y, at.z, Set.of(), 0.0F, 0.0F);
    }

    private static boolean pearl(GameTestHelper helper, ServerPlayer player, Vec3 to) {
        return ForgeEventFactory.onEnderPearlLand(player, to.x, to.y, to.z,
                new ThrownEnderpearl(helper.getLevel(), player), 5.0F, null).isCanceled();
    }

    private static Vec3 center(GameTestHelper helper, BlockPos relative) {
        return Vec3.atBottomCenterOf(helper.absolutePos(relative));
    }

    private static boolean isAt(GameTestHelper helper, Entity entity, BlockPos relative) {
        BlockPos pos = helper.absolutePos(relative);
        return entity.blockPosition().getX() == pos.getX() && entity.blockPosition().getZ() == pos.getZ();
    }

    private static boolean outOfRegion(GameTestHelper helper, Entity entity) {
        return entity.blockPosition().getX() > helper.absolutePos(MAX).getX();
    }

    private static boolean heard(SimulatedPlayer player, String text) {
        return player.received(ClientboundSystemChatPacket.class).stream()
                .anyMatch(packet -> packet.content() != null && packet.content().getString().contains(text));
    }

    private static RegionFixture region(GameTestHelper helper, String id) {
        return RegionFixture.define(helper, id, MIN, MAX);
    }
}
