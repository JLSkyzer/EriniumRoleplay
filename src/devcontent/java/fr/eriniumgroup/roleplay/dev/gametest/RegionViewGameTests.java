package fr.eriniumgroup.roleplay.dev.gametest;

import fr.eriniumgroup.roleplay.core.Reference;
import fr.eriniumgroup.roleplay.protection.event.RegionViewHandler;
import fr.eriniumgroup.roleplay.protection.logic.RegionShape;
import fr.eriniumgroup.roleplay.protection.network.RegionViewPacket;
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
 * Ce que le serveur envoie à un joueur qui affiche les régions. Les gabarits voisins sont à portée : sauf pour un
 * étranger, on vérifie la présence d'un identifiant, jamais la liste exacte.
 */
@GameTestHolder("erinium_roleplay")
@PrefixGameTestTemplate(false)
public final class RegionViewGameTests {

    private static final String TEMPLATE = "vide";
    private static final String BATCH = "view";
    private static final BlockPos MIN = new BlockPos(0, 1, 0);
    private static final BlockPos MAX = new BlockPos(2, 4, 4);
    private static final BlockPos INSIDE = new BlockPos(1, 2, 2);

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void staffReceivesEveryRegion(GameTestHelper helper) {
        RegionFixture first = RegionFixture.define(helper, "view_staff_a", MIN, MAX);
        RegionFixture second = RegionFixture.define(helper, "view_staff_b", MIN, MAX);
        SimulatedPlayer staff = SimulatedPlayer.join(helper, "view_staff", INSIDE, 2);
        RegionViewHandler.setShown(staff, true);
        helper.runAfterDelay(25, () -> {
            try (first; second; staff) {
                List<String> ids = lastIds(helper, staff);
                helper.assertTrue(ids.contains("view_staff_a") && ids.contains("view_staff_b"),
                        "staff : regions absentes " + ids);
                helper.assertTrue(!ids.contains("__global__"), "__global__ envoyee");
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void memberReceivesOnlyTheirRegions(GameTestHelper helper) throws Exception {
        RegionFixture owned = RegionFixture.define(helper, "view_owned", MIN, MAX);
        RegionFixture parent = RegionFixture.define(helper, "view_parent", MIN, MAX);
        RegionFixture child = RegionFixture.define(helper, "view_child", MIN, MAX);
        RegionFixture foreign = RegionFixture.define(helper, "view_foreign", MIN, MAX);
        SimulatedPlayer member = SimulatedPlayer.join(helper, "view_member", INSIDE);
        owned.region().getOwners().addPlayer(member.getUUID());
        parent.region().getMembers().addPlayer(member.getUUID());
        child.region().setParent(parent.region());
        RegionViewHandler.setShown(member, true);
        helper.runAfterDelay(25, () -> {
            try (owned; child; parent; foreign; member) {
                List<String> ids = lastIds(helper, member);
                helper.assertTrue(ids.equals(List.of("view_child", "view_owned", "view_parent")),
                        "membre : " + ids);
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void strangerReceivesAnEmptyList(GameTestHelper helper) {
        RegionFixture region = RegionFixture.define(helper, "view_private", MIN, MAX);
        SimulatedPlayer stranger = SimulatedPlayer.join(helper, "view_stranger", INSIDE);
        RegionViewHandler.setShown(stranger, true);
        helper.runAfterDelay(25, () -> {
            try (region; stranger) {
                List<String> ids = lastIds(helper, stranger);
                helper.assertTrue(ids.isEmpty(), "etranger : " + ids);
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void nothingIsSentUnlessShown(GameTestHelper helper) {
        SimulatedPlayer player = SimulatedPlayer.join(helper, "view_off", INSIDE, 2);
        helper.runAfterDelay(25, () -> {
            helper.assertTrue(views(player).isEmpty(), "regions envoyees sans demande");
            // Témoin : la même lecture voit bien arriver un envoi demandé.
            RegionViewHandler.setShown(player, true);
        });
        helper.runAfterDelay(50, () -> {
            try (player) {
                helper.assertTrue(!views(player).isEmpty(), "rien apres la demande");
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 200)
    public static void changesAreResentAndOnlyChanges(GameTestHelper helper) {
        RegionFixture kept = RegionFixture.define(helper, "view_kept", MIN, MAX);
        RegionFixture removed = RegionFixture.define(helper, "view_removed", MIN, MAX);
        SimulatedPlayer member = SimulatedPlayer.join(helper, "view_change", INSIDE);
        kept.region().getOwners().addPlayer(member.getUUID());
        removed.region().getOwners().addPlayer(member.getUUID());
        RegionViewHandler.setShown(member, true);
        int[] sends = new int[1];
        helper.runAfterDelay(25, () -> {
            helper.assertTrue(lastIds(helper, member).equals(List.of("view_kept", "view_removed")),
                    "premier envoi : " + lastIds(helper, member));
            sends[0] = views(member).size();
            removed.close();
        });
        helper.runAfterDelay(50, () -> {
            helper.assertTrue(lastIds(helper, member).equals(List.of("view_kept")),
                    "apres le retrait : " + lastIds(helper, member));
            helper.assertTrue(views(member).size() == sends[0] + 1, "un envoi pour un changement");
        });
        helper.runAfterDelay(90, () -> {
            try (kept; member) {
                helper.assertTrue(views(member).size() == sends[0] + 1, "renvoi sans changement");
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 200)
    public static void spammingTheKeyDoesNotMultiplySends(GameTestHelper helper) {
        RegionFixture region = RegionFixture.define(helper, "view_spam", MIN, MAX);
        SimulatedPlayer member = SimulatedPlayer.join(helper, "view_spam", INSIDE);
        region.region().getOwners().addPlayer(member.getUUID());
        RegionViewHandler.setShown(member, true);
        int[] sends = new int[1];
        helper.runAfterDelay(25, () -> sends[0] = views(member).size());
        // Une bascule masquer/afficher à chaque tick pendant deux secondes : masquer vide la liste du client, donc
        // chaque calcul donne un envoi. Sans la limite d'un calcul par seconde, il y en aurait un par tick.
        for (int tick = 26; tick < 66; tick++) {
            helper.runAfterDelay(tick, () -> {
                RegionViewHandler.setShown(member, false);
                RegionViewHandler.setShown(member, true);
            });
        }
        helper.runAfterDelay(90, () -> {
            try (region; member) {
                int extra = views(member).size() - sends[0];
                helper.assertTrue(extra >= 1 && extra <= 3, "envois pendant quarante bascules : " + extra);
            }
            helper.succeed();
        });
    }

    /** « Voir en jeu » alors que l'affichage est déjà allumé : le client a vidé sa liste, il la lui faut à nouveau. */
    @GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 200)
    public static void askingAgainSendsTheListAgain(GameTestHelper helper) {
        RegionFixture region = RegionFixture.define(helper, "view_again", MIN, MAX);
        SimulatedPlayer member = SimulatedPlayer.join(helper, "view_again", INSIDE);
        region.region().getOwners().addPlayer(member.getUUID());
        RegionViewHandler.setShown(member, true);
        int[] sends = new int[1];
        helper.runAfterDelay(25, () -> {
            sends[0] = views(member).size();
            RegionViewHandler.setShown(member, true);
        });
        helper.runAfterDelay(50, () -> {
            try (region; member) {
                helper.assertTrue(views(member).size() == sends[0] + 1,
                        "liste non renvoyee : " + views(member).size() + " envois apres " + sends[0]);
            }
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void packetKeepsShapesAcrossTheWire(GameTestHelper helper) {
        RegionViewPacket sent = new RegionViewPacket(helper.getLevel().dimension().location(), List.of(
                new RegionShape("cube", -5, RegionShape.Kind.CUBOID, -64, 319,
                        List.of(new RegionShape.Column(-1_000_000, 7), new RegionShape.Column(3, 1_000_000))),
                new RegionShape("poly", 12, RegionShape.Kind.POLYGON, 0, 10, List.of(new RegionShape.Column(0, 0),
                        new RegionShape.Column(5, 0), new RegionShape.Column(0, 5)))));
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        sent.encode(buf);
        RegionViewPacket read = RegionViewPacket.decode(buf);
        helper.assertTrue(sent.equals(read), "paquet altere : " + read);
        helper.succeed();
    }

    /** Les paquets d'affichage reçus, lus comme le ferait le client. */
    private static List<RegionViewPacket> views(SimulatedPlayer player) {
        return player.received(ClientboundCustomPayloadPacket.class).stream()
                .filter(packet -> packet.getIdentifier().equals(Reference.id("main")))
                .map(ClientboundCustomPayloadPacket::getData)
                .filter(data -> data.readUnsignedByte() == 1)
                .map(RegionViewPacket::decode)
                .toList();
    }

    private static List<String> lastIds(GameTestHelper helper, SimulatedPlayer player) {
        List<RegionViewPacket> views = views(player);
        helper.assertTrue(!views.isEmpty(), "aucun envoi recu");
        return views.get(views.size() - 1).regions().stream().map(RegionShape::id).toList();
    }
}
