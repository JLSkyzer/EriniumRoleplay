package fr.eriniumgroup.roleplay.dev.gametest;

import net.minecraft.world.level.block.Blocks;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.network.protocol.game.ClientboundPlayerChatPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.level.GameType;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.Set;

/** Ce que les flags font au corps et à la parole d'un joueur. La région couvre x = 0 à 2. */
@GameTestHolder("erinium_roleplay")
@PrefixGameTestTemplate(false)
public final class PlayerStateGameTests {

    private static final String TEMPLATE = "vide";
    private static final String BATCH = "etat";
    private static final BlockPos MIN = new BlockPos(0, 1, 0);
    private static final BlockPos MAX = new BlockPos(2, 4, 4);
    private static final BlockPos INSIDE = new BlockPos(1, 2, 2);
    private static final BlockPos OUTSIDE = new BlockPos(4, 2, 2);

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void invincibleStopsDamageButNotKill(GameTestHelper helper) {
        try (RegionFixture region = region(helper, "god")) {
            region.region().setFlag(Flags.INVINCIBILITY, StateFlag.State.ALLOW);
            try (SimulatedPlayer inside = survivor(helper, "god_in", INSIDE);
                 SimulatedPlayer outside = survivor(helper, "god_out", OUTSIDE)) {
                DamageSource hit = helper.getLevel().damageSources().generic();
                helper.assertTrue(hurts(outside, hit), "degats : le temoin ne subit rien");
                helper.assertTrue(!hurts(inside, hit), "invincible : blesse dans la region");
                helper.assertTrue(hurts(inside, helper.getLevel().damageSources().genericKill()),
                        "invincible : /kill arrete");
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void fallDamageDenyStopsFallsOnly(GameTestHelper helper) {
        try (RegionFixture region = region(helper, "fall")) {
            region.region().setFlag(Flags.FALL_DAMAGE, StateFlag.State.DENY);
            try (SimulatedPlayer inside = survivor(helper, "fall_in", INSIDE);
                 SimulatedPlayer outside = survivor(helper, "fall_out", OUTSIDE)) {
                DamageSource fall = helper.getLevel().damageSources().fall();
                helper.assertTrue(hurts(outside, fall), "chute : le temoin ne subit rien");
                helper.assertTrue(!hurts(inside, fall), "fall-damage : chute comptee dans la region");
                helper.assertTrue(hurts(inside, helper.getLevel().damageSources().generic()),
                        "fall-damage : tous les degats arretes");
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void naturalRegenDenyKeepsHealthDown(GameTestHelper helper) {
        try (RegionFixture region = region(helper, "regen")) {
            region.region().setFlag(Flags.HEALTH_REGEN, StateFlag.State.DENY);
            try (SimulatedPlayer inside = survivor(helper, "regen_in", INSIDE);
                 SimulatedPlayer outside = survivor(helper, "regen_out", OUTSIDE)) {
                for (ServerPlayer player : new ServerPlayer[] {inside, outside}) {
                    player.setHealth(5.0F);
                    player.getFoodData().setFoodLevel(20);
                    player.getFoodData().setSaturation(5.0F);
                    for (int i = 0; i < 100; i++) {
                        player.getFoodData().tick(player);
                    }
                }
                helper.assertTrue(outside.getHealth() > 5.0F, "regen : le temoin n'a rien repris");
                helper.assertTrue(inside.getHealth() == 5.0F, "natural-health-regen : vie rendue dans la region");
                inside.heal(3.0F);
                helper.assertTrue(inside.getHealth() == 8.0F, "natural-health-regen : les autres soins sont arretes");
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void hungerDrainDenyKeepsTheFoodBar(GameTestHelper helper) {
        try (RegionFixture region = region(helper, "hunger")) {
            region.region().setFlag(Flags.HUNGER_DRAIN, StateFlag.State.DENY);
            try (SimulatedPlayer inside = survivor(helper, "food_in", INSIDE);
                 SimulatedPlayer outside = survivor(helper, "food_out", OUTSIDE)) {
                for (ServerPlayer player : new ServerPlayer[] {inside, outside}) {
                    player.getFoodData().setFoodLevel(10);
                    player.getFoodData().setSaturation(0.0F);
                    for (int i = 0; i < 20; i++) {
                        player.causeFoodExhaustion(4.5F);
                        ForgeEventFactory.onPlayerPreTick(player);
                        player.getFoodData().tick(player);
                    }
                }
                helper.assertTrue(outside.getFoodData().getFoodLevel() < 10, "faim : le temoin n'a pas faim");
                helper.assertTrue(inside.getFoodData().getFoodLevel() == 10, "natural-hunger-drain : la faim baisse");
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void sendChatDenySilencesTheRegion(GameTestHelper helper) {
        try (RegionFixture region = region(helper, "mute")) {
            region.region().setFlag(Flags.SEND_CHAT, StateFlag.State.DENY);
            try (SimulatedPlayer inside = SimulatedPlayer.join(helper, "mute_in", INSIDE);
                 SimulatedPlayer outside = SimulatedPlayer.join(helper, "mute_out", OUTSIDE)) {
                helper.assertTrue(said(outside) != null, "chat : le temoin ne parle pas");
                helper.assertTrue(said(inside) == null, "send-chat : parle depuis la region");
                helper.assertTrue(Heard.keys(inside, "protection.deny", "protection.what.chat"), "send-chat : pas de message de refus");
            }
        }
        helper.succeed();
    }

    /** La vraie diffusion du serveur : le destinataire dans la région n'entend pas la discussion, mais {@code /say} oui. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void receiveChatDenyDeafensTheRegion(GameTestHelper helper) {
        try (RegionFixture region = region(helper, "deaf")) {
            region.region().setFlag(Flags.RECEIVE_CHAT, StateFlag.State.DENY);
            try (SimulatedPlayer inside = SimulatedPlayer.join(helper, "deaf_in", INSIDE);
                 SimulatedPlayer outside = SimulatedPlayer.join(helper, "deaf_out", OUTSIDE);
                 SimulatedPlayer speaker = SimulatedPlayer.join(helper, "speaker", OUTSIDE)) {
                int insideBefore = chats(inside);
                int outsideBefore = chats(outside);
                broadcast(speaker, ChatType.CHAT);
                helper.assertTrue(chats(outside) == outsideBefore + 1, "chat : le temoin n'entend rien");
                helper.assertTrue(chats(inside) == insideBefore, "receive-chat : entendu dans la region");
                broadcast(speaker, ChatType.SAY_COMMAND);
                helper.assertTrue(chats(inside) == insideBefore + 1, "receive-chat : /say filtre aussi");
            }
        }
        helper.succeed();
    }

    /** Forge rend 1 même pour une commande annulée : on regarde si {@code /list} a répondu. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void blockedAndAllowedCommands(GameTestHelper helper) {
        try (RegionFixture region = region(helper, "cmds")) {
            region.region().setFlag(Flags.BLOCKED_CMDS, Set.of("/list"));
            try (SimulatedPlayer inside = SimulatedPlayer.join(helper, "cmd_in", INSIDE);
                 SimulatedPlayer outside = SimulatedPlayer.join(helper, "cmd_out", OUTSIDE)) {
                run(outside, "list");
                helper.assertTrue(listings(outside) == 1, "commande : le temoin n'a pas de reponse");
                run(inside, "list");
                helper.assertTrue(listings(inside) == 0, "blocked-cmds : /list passe dans la region");
                helper.assertTrue(Heard.keys(inside, "protection.what.command", "/list"), "blocked-cmds : pas de message de refus");
                region.region().setFlag(Flags.BLOCKED_CMDS, null);
                region.region().setFlag(Flags.ALLOWED_CMDS, Set.of("/list"));
                run(inside, "list");
                helper.assertTrue(listings(inside) == 1, "allowed-cmds : la commande permise est refusee");
                run(inside, "help");
                helper.assertTrue(Heard.keys(inside, "protection.what.command", "/help"), "allowed-cmds : une autre commande passe");
            }
        }
        helper.succeed();
    }

    /** Sans message réglé sur la région, un joueur lit les refus en français. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void defaultRefusalsAreTranslationKeys(GameTestHelper helper) {
        try (RegionFixture region = region(helper, "french")) {
            helper.setBlock(INSIDE.below(), Blocks.STONE);
            try (SimulatedPlayer stranger = survivor(helper, "french_in", INSIDE)) {
                int result = ForgeHooks.onBlockBreakEvent(helper.getLevel(), GameType.SURVIVAL, stranger,
                        helper.absolutePos(INSIDE.below()));
                helper.assertTrue(result == -1, "casse : non refusee");
                helper.assertTrue(Heard.keys(stranger, "protection.deny", "protection.what.break"),
                        "le refus n'est pas une cle");
                helper.assertTrue("protection.deny.entry".equals(Flags.ENTRY_DENY_MESSAGE.getDefault())
                        && "protection.deny.exit".equals(Flags.EXIT_DENY_MESSAGE.getDefault()),
                        "les messages par defaut d'entree et de sortie ne sont pas des cles");
            }
        }
        helper.succeed();
    }

    private static SimulatedPlayer survivor(GameTestHelper helper, String name, BlockPos at) {
        SimulatedPlayer player = SimulatedPlayer.join(helper, name, at);
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    private static boolean hurts(ServerPlayer player, DamageSource source) {
        return ForgeHooks.onPlayerAttack(player, source, 4.0F);
    }

    /** Le message du staff reste son texte ; seul le geste, que le serveur ajoute, est traduit chez le joueur. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void aStaffRefusalKeepsItsTextAndTranslatesTheGesture(GameTestHelper helper) {
        try (RegionFixture region = region(helper, "words")) {
            region.region().setFlag(Flags.DENY_MESSAGE, "&cInterdit de %what% ici !");
            helper.setBlock(INSIDE.below(), Blocks.STONE);
            try (SimulatedPlayer stranger = survivor(helper, "words_in", INSIDE)) {
                ForgeHooks.onBlockBreakEvent(helper.getLevel(), GameType.SURVIVAL, stranger,
                        helper.absolutePos(INSIDE.below()));
                helper.assertTrue(heard(stranger, "Interdit de ") && heard(stranger, " ici !"), "texte du staff perdu");
                helper.assertTrue(Heard.keys(stranger, "protection.what.break"), "le geste n'est pas traduit");
                helper.assertTrue(!heard(stranger, "%what%"), "%what% est reste tel quel");
            }
        }
        helper.succeed();
    }

    private static Component said(ServerPlayer player) {
        return ForgeHooks.onServerChatSubmittedEvent(player, "salut", Component.literal("salut"));
    }

    private static void broadcast(ServerPlayer speaker, net.minecraft.resources.ResourceKey<ChatType> type) {
        speaker.server.getPlayerList().broadcastChatMessage(
                PlayerChatMessage.unsigned(speaker.getUUID(), "bonjour"), speaker, ChatType.bind(type, speaker));
    }

    private static int chats(SimulatedPlayer player) {
        return player.received(ClientboundPlayerChatPacket.class).size();
    }

    private static void run(ServerPlayer player, String command) {
        player.server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), command);
    }

    private static long listings(SimulatedPlayer player) {
        return player.received(ClientboundSystemChatPacket.class).stream()
                .filter(packet -> packet.content() != null && packet.content().getString().contains("players online"))
                .count();
    }

    private static boolean heard(SimulatedPlayer player, String text) {
        return player.received(ClientboundSystemChatPacket.class).stream()
                .anyMatch(packet -> packet.content() != null && packet.content().getString().contains(text));
    }

    private static RegionFixture region(GameTestHelper helper, String id) {
        return RegionFixture.define(helper, id, MIN, MAX);
    }
}
