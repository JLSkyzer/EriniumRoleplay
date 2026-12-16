package fr.eriniumgroup.roleplay.dev.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.eriniumgroup.roleplay.auth.AuthConfig;
import fr.eriniumgroup.roleplay.auth.AuthFeature;
import fr.eriniumgroup.roleplay.auth.network.AuthStatePacket;
import fr.eriniumgroup.roleplay.core.Reference;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundDisconnectPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PressurePlateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Le gel d'une session non connectée, vu de l'intérieur du serveur : ce que les événements, les commandes et les blocs
 * laissent faire à un joueur gelé, et ce qui redevient possible dès qu'on le libère. Le module est inactif en
 * GameTest ({@code AUTO}, serveur non dédié) : chaque essai appelle {@link AuthFeature#begin} lui-même, comme le fera
 * le mixin d'arrivée.
 */
@GameTestHolder("erinium_roleplay")
@PrefixGameTestTemplate(false)
public final class AuthFreezeGameTests {

    private static final String TEMPLATE = "vide";
    private static final String BATCH = "auth_freeze";
    private static final BlockPos STAND = new BlockPos(2, 2, 2);
    private static final BlockPos FLOOR = new BlockPos(2, 1, 2);
    private static final BlockPos NEXT = new BlockPos(3, 2, 2);
    private static final AtomicInteger NEXT_ADDRESS = new AtomicInteger();

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void frozenPlayerCannotBreakPlaceInteractOrAttack(GameTestHelper helper) {
        helper.setBlock(NEXT, Blocks.STONE);
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(1, 2, 2));
        try (SimulatedPlayer player = frozen(helper, "gel_gestes", 0)) {
            player.gameMode.destroyBlock(helper.absolutePos(NEXT));
            helper.assertBlockPresent(Blocks.STONE, NEXT);
            BlockPos target = helper.absolutePos(FLOOR);
            player.gameMode.useItemOn(player, helper.getLevel(), new ItemStack(Items.DIRT), InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(target), Direction.UP, target, false));
            helper.assertBlockPresent(Blocks.AIR, STAND);
            float before = pig.getHealth();
            player.attack(pig);
            helper.assertTrue(pig.getHealth() == before, "un joueur gelé a blessé un animal : " + pig.getHealth());
            // Le même geste réussit une fois la session libérée : le test mesure bien le gel et non la scène.
            AuthFeature.release(player);
            player.gameMode.destroyBlock(helper.absolutePos(NEXT));
            helper.assertBlockPresent(Blocks.AIR, NEXT);
            player.attack(pig);
            helper.assertTrue(pig.getHealth() < before, "le joueur libéré n'a pas pu attaquer");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void frozenPlayerCannotChatOrRunAnyCommandEvenAsOp(GameTestHelper helper) {
        try (SimulatedPlayer player = frozen(helper, "gel_ordres", 3)) {
            helper.assertTrue(MinecraftForge.EVENT_BUS.post(
                    new ServerChatEvent(player, "bonjour", Component.literal("bonjour"))), "le chat est passé");
            for (String line : List.of("gamemode creative", "op gel_ordres", "auth reset gel_ordres", "motdepasse")) {
                run(player, line);
                helper.assertTrue(player.gameMode.getGameModeForPlayer() == GameType.SURVIVAL,
                        "« /" + line + " » a été exécutée par un joueur gelé");
            }
            helper.assertFalse(player.server.getPlayerList().isOp(player.getGameProfile()), "un joueur gelé s'est fait opérateur");
            AuthFeature.release(player);
            helper.assertFalse(MinecraftForge.EVENT_BUS.post(
                    new ServerChatEvent(player, "bonjour", Component.literal("bonjour"))), "le chat reste bloqué");
            run(player, "gamemode creative");
            helper.assertTrue(player.gameMode.getGameModeForPlayer() == GameType.CREATIVE,
                    "l'opérateur libéré n'a pas pu changer de mode");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void frozenPlayerTakesNoDamageAndWritesNoPersistentState(GameTestHelper helper) {
        try (SimulatedPlayer player = frozen(helper, "gel_degats", 0)) {
            // Dégâts « hors du monde » : ils passent la protection d'apparition de vanilla (3 s), qui masquerait le gel.
            float health = player.getHealth();
            helper.assertFalse(player.hurt(player.damageSources().fellOutOfWorld(), 4.0F), "le coup a porté");
            helper.assertTrue(player.getHealth() == health, "la santé a changé : " + player.getHealth());
            CompoundTag saved = new CompoundTag();
            player.saveWithoutId(saved);
            helper.assertFalse(saved.getBoolean("Invulnerable"), "invulnérabilité écrite dans les données du joueur");
            helper.assertTrue(saved.getInt("playerGameType") == GameType.SURVIVAL.getId(), "mode de jeu modifié");
            helper.assertFalse(player.isInvulnerable() || player.getAbilities().invulnerable, "joueur rendu invulnérable");
            helper.assertTrue(player.gameMode.getGameModeForPlayer() == GameType.SURVIVAL, "mode de jeu modifié");
            AuthFeature.release(player);
            helper.assertTrue(player.hurt(player.damageSources().fellOutOfWorld(), 4.0F), "le joueur libéré reste invulnérable");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void frozenPlayerDoesNotTriggerPressurePlate(GameTestHelper helper) {
        helper.setBlock(FLOOR, Blocks.STONE);
        helper.setBlock(STAND, Blocks.STONE_PRESSURE_PLATE);
        try (SimulatedPlayer player = frozen(helper, "gel_plaque", 0)) {
            helper.assertTrue(player.isIgnoringBlockTriggers(), "le joueur gelé déclenche les blocs");
            press(helper, player);
            helper.assertBlockProperty(STAND, PressurePlateBlock.POWERED, false);
            AuthFeature.release(player);
            helper.assertFalse(player.isIgnoringBlockTriggers(), "le joueur libéré ne déclenche toujours rien");
            press(helper, player);
            helper.assertBlockProperty(STAND, PressurePlateBlock.POWERED, true);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void frozenPlayerIsKeptWhereItStood(GameTestHelper helper) {
        SimulatedPlayer player = frozen(helper, "gel_place", 0);
        Vec3 anchor = player.position();
        player.setPos(anchor.add(3.0, 0.0, 2.0));
        helper.runAfterDelay(3, () -> {
            try {
                helper.assertTrue(player.position().distanceToSqr(anchor) < 0.01,
                        "le joueur gelé a bougé : " + player.position() + " au lieu de " + anchor);
                helper.succeed();
            } finally {
                player.close();
            }
        });
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void releaseUnfreezesEverything(GameTestHelper helper) {
        try (SimulatedPlayer player = frozen(helper, "gel_libre", 0)) {
            helper.assertTrue(AuthFeature.frozen(player), "la session n'est pas gelée au départ");
            AuthFeature.release(player);
            helper.assertFalse(AuthFeature.frozen(player), "la session est restée gelée");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void playerWithoutSessionIsNeverFrozen(GameTestHelper helper) {
        try (SimulatedPlayer player = SimulatedPlayer.join(helper, "gel_aucun", STAND)) {
            helper.assertFalse(AuthFeature.frozen(player), "module inactif : un joueur est gelé");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void thirdPendingSessionFromTheSameAddressIsRefused(GameTestHelper helper) {
        String address = "10.30." + NEXT_ADDRESS.incrementAndGet() + ".1";
        try (SimulatedPlayer first = frozenFrom(helper, "gel_adr_un", 0, address);
             SimulatedPlayer second = frozenFrom(helper, "gel_adr_deux", 0, address);
             SimulatedPlayer third = frozenFrom(helper, "gel_adr_trois", 0, address);
             SimulatedPlayer elsewhere = frozen(helper, "gel_adr_autre", 0)) {
            helper.assertTrue(first.received(ClientboundDisconnectPacket.class).isEmpty()
                    && second.received(ClientboundDisconnectPacket.class).isEmpty(), "une des deux premières est renvoyée");
            helper.assertFalse(third.received(ClientboundDisconnectPacket.class).isEmpty(),
                    "la troisième session de la même adresse n'est pas refusée");
            helper.assertTrue(AuthFeature.frozen(third), "la session refusée n'est pas gelée pendant son renvoi");
            helper.assertTrue(elsewhere.received(ClientboundDisconnectPacket.class).isEmpty(),
                    "une autre adresse est refusée à tort");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = "auth_freeze_timeout", timeoutTicks = 100)
    public static void timeoutKicksAfterConfiguredDelay(GameTestHelper helper) {
        AuthConfig.forceTimeoutTicksForTests(10);
        SimulatedPlayer player = frozen(helper, "gel_delai", 0);
        helper.runAfterDelay(6, () -> helper.assertTrue(player.received(ClientboundDisconnectPacket.class).isEmpty(),
                "renvoyé avant la fin du délai"));
        helper.runAfterDelay(20, () -> {
            try {
                helper.assertFalse(player.received(ClientboundDisconnectPacket.class).isEmpty(),
                        "le joueur n'a pas été renvoyé après le délai");
                helper.succeed();
            } finally {
                AuthConfig.forceTimeoutTicksForTests(null);
                player.close();
            }
        });
    }

    @GameTest(template = TEMPLATE, batch = "auth_freeze_state", timeoutTicks = 200)
    public static void stateReminderIsResentWhileFrozen(GameTestHelper helper) {
        SimulatedPlayer player = frozen(helper, "gel_rappel", 0);
        List<JsonObject> first = states(player);
        helper.assertTrue(first.size() == 1, "état reçu à l'arrivée : " + first.size());
        helper.assertTrue("register".equals(first.get(0).get("phase").getAsString()), "phase : " + first.get(0));
        helper.runAfterDelay(110, () -> {
            try {
                List<JsonObject> all = states(player);
                helper.assertTrue(all.size() >= 2, "aucun rappel reçu : " + all.size());
                helper.assertTrue(all.get(1).get("remaining").getAsInt() < all.get(0).get("remaining").getAsInt(),
                        "le délai restant ne diminue pas : " + all);
                AuthFeature.release(player);
                int count = states(player).size();
                helper.assertTrue(count >= 2, "état de fin attendu");
                helper.assertTrue("done".equals(states(player).get(count - 1).get("phase").getAsString()),
                        "la page n'a pas été informée de la connexion");
                helper.succeed();
            } finally {
                player.close();
            }
        });
    }

    // ------------------------------------------------------------------------------------------------ aides

    /** Un joueur connecté dont la session est gelée, comme à son arrivée sur un serveur sans authentification Mojang. */
    private static SimulatedPlayer frozen(GameTestHelper helper, String name, int permissionLevel) {
        return frozenFrom(helper, name, permissionLevel, "10.20." + NEXT_ADDRESS.incrementAndGet() + ".1");
    }

    /** Une adresse neuve par joueur : les essais d'un même lot tournent ensemble et partageraient sinon le plafond. */
    private static SimulatedPlayer frozenFrom(GameTestHelper helper, String name, int permissionLevel, String address) {
        SimulatedPlayer player = SimulatedPlayer.join(helper, name, STAND, permissionLevel);
        AuthFeature.begin(player.connection.connection, player, address);
        return player;
    }

    private static void run(SimulatedPlayer player, String line) {
        player.server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), line);
    }

    /** Fait ce que ferait le déplacement du joueur sur la plaque. */
    private static void press(GameTestHelper helper, SimulatedPlayer player) {
        BlockState state = helper.getBlockState(STAND);
        state.entityInside(helper.getLevel(), helper.absolutePos(STAND), player);
    }

    /** Les états de page reçus, lus comme le ferait le client. */
    private static List<JsonObject> states(SimulatedPlayer player) {
        return player.received(ClientboundCustomPayloadPacket.class).stream()
                .filter(packet -> packet.getIdentifier().equals(Reference.id("main")))
                .map(ClientboundCustomPayloadPacket::getData)
                .filter(data -> data.readUnsignedByte() == 21)
                .map(data -> JsonParser.parseString(AuthStatePacket.decode(data).json()).getAsJsonObject())
                .toList();
    }
}
