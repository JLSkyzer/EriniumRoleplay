package fr.eriniumgroup.roleplay.dev.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sk89q.worldguard.protection.flags.Flags;
import fr.eriniumgroup.roleplay.core.Reference;
import fr.eriniumgroup.roleplay.protection.network.PageRequestPacket;
import fr.eriniumgroup.roleplay.protection.network.PageStatePacket;
import fr.eriniumgroup.roleplay.protection.page.RegionPageHandler;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * Le fil entre la page et le serveur. Les joueurs sont des propriétaires : ils ne voient que leur région, donc les
 * essais voisins ne changent pas ce qu'ils reçoivent.
 */
@GameTestHolder("erinium_roleplay")
@PrefixGameTestTemplate(false)
public final class RegionPageNetworkGameTests {

    private static final String TEMPLATE = "vide";
    private static final String BATCH = "page_net";
    private static final BlockPos MIN = new BlockPos(0, 1, 0);
    private static final BlockPos MAX = new BlockPos(2, 4, 4);
    private static final BlockPos INSIDE = new BlockPos(1, 2, 2);
    private static final String OPEN = "{\"a\":\"open\"}";

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void openSendsStateWithCatalogue(GameTestHelper helper) {
        try (RegionFixture region = RegionFixture.define(helper, "net_open", MIN, MAX);
             SimulatedPlayer owner = SimulatedPlayer.join(helper, "net_open", INSIDE)) {
            region.region().getOwners().addPlayer(owner.getUUID());
            RegionPageHandler.receive(owner, OPEN);
            List<JsonObject> messages = messages(owner);
            helper.assertTrue(messages.size() == 1 && "etat".equals(messages.get(0).get("t").getAsString()),
                    "recu : " + messages.size());
            helper.assertTrue(messages.get(0).has("flags") && messages.get(0).getAsJsonArray("regions").size() == 1,
                    "etat incomplet");
            RegionPageHandler.receive(owner, "{\"a\":\"select\",\"region\":\"net_open\"}");
            JsonObject selected = messages(owner).get(1);
            helper.assertTrue(!selected.has("flags") && "net_open".equals(
                    selected.getAsJsonObject("choisie").get("id").getAsString()), "selection : " + selected);
            RegionPageHandler.receive(owner, "pas du json");
            helper.assertTrue(messages(owner).size() == 2, "reponse a une demande illisible");
            RegionPageHandler.receive(owner, "{\"a\":\"close\"}");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 200)
    public static void changesArePushedOnceWhilePageIsOpen(GameTestHelper helper) {
        RegionFixture region = RegionFixture.define(helper, "net_push", MIN, MAX);
        SimulatedPlayer owner = SimulatedPlayer.join(helper, "net_push", INSIDE);
        SimulatedPlayer idle = SimulatedPlayer.join(helper, "net_idle", INSIDE, 2);
        region.region().getOwners().addPlayer(owner.getUUID());
        RegionPageHandler.receive(owner, OPEN);
        // Quelqu'un d'autre change la région.
        helper.runAfterDelay(5, () -> region.region().setFlag(Flags.GREET_MESSAGE, "Bonjour"));
        helper.runAfterDelay(50, () -> {
            helper.assertTrue(messages(owner).size() == 2, "envois apres un changement : " + messages(owner).size());
            helper.assertTrue(messages(idle).isEmpty(), "envoi sans page ouverte");
            RegionPageHandler.receive(owner, "{\"a\":\"close\"}");
            region.region().setPriority(3);
        });
        helper.runAfterDelay(100, () -> {
            try (region; owner; idle) {
                helper.assertTrue(messages(owner).size() == 2, "envoi apres la fermeture");
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 100)
    public static void actionsAnswerThenResendTheState(GameTestHelper helper) {
        RegionFixture region = RegionFixture.define(helper, "net_act", MIN, MAX);
        SimulatedPlayer owner = SimulatedPlayer.join(helper, "net_act", INSIDE);
        region.region().getOwners().addPlayer(owner.getUUID());
        RegionPageHandler.receive(owner, OPEN);
        // Refusée : la page doit tout de même recevoir l'état, pour remettre son champ d'aplomb.
        RegionPageHandler.receive(owner, "{\"a\":\"priority\",\"monde\":\"minecraft:overworld\","
                + "\"region\":\"net_act\",\"valeur\":\"9\"}");
        JsonObject answer = messages(owner).get(1);
        helper.assertTrue("message".equals(answer.get("t").getAsString()) && !answer.get("ok").getAsBoolean(),
                "reponse : " + answer);
        // Le serveur n'envoie aucune phrase : une clé, que le client traduit dans la langue du joueur.
        helper.assertTrue(answer.get("texte").isJsonObject() && answer.getAsJsonObject("texte").has("translate")
                && answer.getAsJsonObject("texte").get("translate").getAsString().startsWith("cadastre.msg."),
                "la réponse n'est pas une clé : " + answer);
        helper.runAfterDelay(3, () -> {
            try (region; owner) {
                List<JsonObject> messages = messages(owner);
                helper.assertTrue(messages.size() == 3 && "etat".equals(messages.get(2).get("t").getAsString()),
                        "etat non renvoye : " + messages.size());
                RegionPageHandler.receive(owner, "{\"a\":\"close\"}");
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 100)
    public static void floodIsIgnored(GameTestHelper helper) {
        SimulatedPlayer player = SimulatedPlayer.join(helper, "net_flood", INSIDE);
        for (int i = 0; i < 100; i++) {
            RegionPageHandler.receive(player, OPEN);
        }
        helper.assertTrue(messages(player).size() == 10, "rafale : " + messages(player).size() + " reponses");
        for (int tick = 1; tick <= 40; tick++) {
            helper.runAfterDelay(tick, () -> {
                for (int i = 0; i < 5; i++) {
                    RegionPageHandler.receive(player, OPEN);
                }
            });
        }
        helper.runAfterDelay(41, () -> {
            try (player) {
                // Deux nouvelles secondes entamées : au plus vingt réponses de plus, contre deux cents demandes.
                int total = messages(player).size();
                helper.assertTrue(total > 10 && total <= 30, "en continu : " + total);
                RegionPageHandler.receive(player, "{\"a\":\"close\"}");
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void packetsSurviveTheWire(GameTestHelper helper) {
        PageRequestPacket request = new PageRequestPacket("{\"a\":\"open\",\"nom\":\"é à €\"}");
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        request.encode(buf);
        helper.assertTrue(request.equals(PageRequestPacket.decode(buf)), "demande alteree");
        PageStatePacket state = new PageStatePacket("x".repeat(899_000) + "é".repeat(500));
        buf = new FriendlyByteBuf(Unpooled.buffer());
        state.encode(buf);
        helper.assertTrue(state.equals(PageStatePacket.decode(buf)), "etat altere");
        helper.succeed();
    }

    /** Les messages reçus par la page du joueur, lus comme le ferait le client. */
    private static List<JsonObject> messages(SimulatedPlayer player) {
        return player.received(ClientboundCustomPayloadPacket.class).stream()
                .filter(packet -> packet.getIdentifier().equals(Reference.id("main")))
                .map(ClientboundCustomPayloadPacket::getData)
                .filter(data -> data.readUnsignedByte() == 3)
                .map(data -> JsonParser.parseString(PageStatePacket.decode(data).json()).getAsJsonObject())
                .toList();
    }
}
