package fr.eriniumgroup.roleplay.dev.gametest;

import fr.eriniumgroup.roleplay.auth.AuthSession;
import fr.eriniumgroup.roleplay.auth.network.AuthGate;
import fr.eriniumgroup.roleplay.core.Reference;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.embedded.EmbeddedChannel;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.LastSeenMessages;
import net.minecraft.network.chat.MessageSignature;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundDisguisedChatPacket;
import net.minecraft.network.protocol.game.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import net.minecraft.network.protocol.game.ServerboundChatPacket;
import net.minecraft.network.protocol.game.ServerboundChatSessionUpdatePacket;
import net.minecraft.network.protocol.game.ServerboundClientInformationPacket;
import net.minecraft.network.protocol.game.ServerboundCommandSuggestionPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundMoveVehiclePacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.network.protocol.game.ServerboundPongPacket;
import net.minecraft.network.protocol.game.ServerboundResourcePackPacket;
import net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.commands.arguments.ArgumentSignatures;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.time.Instant;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.UUID;

/**
 * Le filtre de paquets d'une session non connectée : liste blanche. Les paquets sont écrits dans un canal en mémoire
 * où le filtre précède un simple enregistreur ; ce qui arrive à l'enregistreur est ce qui atteindrait le serveur.
 */
@GameTestHolder("erinium_roleplay")
@PrefixGameTestTemplate(false)
public final class AuthGateGameTests {

    private static final String TEMPLATE = "vide";
    private static final String BATCH = "auth_gate";

    /** Ce qui traverse le filtre. */
    private static final class Recorder extends ChannelInboundHandlerAdapter {
        final List<Object> passed = new ArrayList<>();

        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) {
            passed.add(msg);
        }
    }

    private record Rig(AuthSession session, EmbeddedChannel channel, Recorder recorder) {
        /** Écrit le paquet et dit s'il a traversé le filtre. */
        boolean passes(Packet<?> packet) {
            int before = recorder.passed.size();
            channel.writeInbound(packet);
            channel.runPendingTasks();
            return recorder.passed.size() > before;
        }
    }

    private static Rig rig() {
        AuthSession session = new AuthSession(UUID.randomUUID(), "Alice", "1.1.1.1");
        Recorder recorder = new Recorder();
        EmbeddedChannel channel = new EmbeddedChannel();
        channel.pipeline().addLast("recorder", recorder);
        AuthGate.install(channel, session);
        return new Rig(session, channel, recorder);
    }

    private static ServerboundCustomPayloadPacket payload(ResourceLocation channel, int discriminator) {
        FriendlyByteBuf data = new FriendlyByteBuf(Unpooled.buffer());
        data.writeByte(discriminator);
        data.writeUtf("contenu");
        return new ServerboundCustomPayloadPacket(channel, data);
    }

    private static LastSeenMessages.Update noAck() {
        return new LastSeenMessages.Update(0, new BitSet());
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void gateInstallsBeforeThePacketHandler(GameTestHelper helper) {
        EmbeddedChannel channel = new EmbeddedChannel();
        channel.pipeline().addLast("packet_handler", new ChannelInboundHandlerAdapter());
        AuthGate.install(channel, new AuthSession(UUID.randomUUID(), "Alice", "1.1.1.1"));
        List<String> names = channel.pipeline().names();
        helper.assertTrue(names.indexOf(AuthGate.NAME) >= 0
                && names.indexOf(AuthGate.NAME) < names.indexOf("packet_handler"), "ordre : " + names);
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void gateDropsMovementChatCommandInventoryVehicleAndCreativePackets(GameTestHelper helper) {
        Rig rig = rig();
        List<Packet<?>> dropped = new ArrayList<>();
        dropped.add(new ServerboundMovePlayerPacket.Pos(1, 2, 3, true));
        dropped.add(new ServerboundMovePlayerPacket.PosRot(1, 2, 3, 0, 0, true));
        dropped.add(new ServerboundChatPacket("bonjour", Instant.now(), 0L, (MessageSignature) null, noAck()));
        dropped.add(new ServerboundChatCommandPacket("gamemode creative", Instant.now(), 0L, ArgumentSignatures.EMPTY,
                noAck()));
        dropped.add(new ServerboundContainerClickPacket(0, 0, 0, 0, ClickType.PICKUP, ItemStack.EMPTY,
                new Int2ObjectOpenHashMap<>()));
        FriendlyByteBuf vehicle = new FriendlyByteBuf(Unpooled.buffer());
        vehicle.writeDouble(1).writeDouble(2).writeDouble(3).writeFloat(0).writeFloat(0);
        dropped.add(new ServerboundMoveVehiclePacket(vehicle));
        dropped.add(new ServerboundSetCreativeModeSlotPacket(36, ItemStack.EMPTY));
        dropped.add(new ServerboundUseItemOnPacket(InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.ZERO, Direction.UP, BlockPos.ZERO, false), 0));
        FriendlyByteBuf command = new FriendlyByteBuf(Unpooled.buffer());
        command.writeVarInt(1).writeEnum(ServerboundPlayerCommandPacket.Action.START_SPRINTING).writeVarInt(0);
        dropped.add(new ServerboundPlayerCommandPacket(command));
        dropped.add(new ServerboundCommandSuggestionPacket(1, "/op "));
        for (Packet<?> packet : dropped) {
            helper.assertTrue(!rig.passes(packet), "a traverse le filtre : " + packet.getClass().getSimpleName());
        }
        helper.assertTrue(rig.recorder().passed.isEmpty(), "rien ne doit arriver au serveur");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void gatePassesWhitelistedPackets(GameTestHelper helper) {
        Rig rig = rig();
        helper.assertTrue(rig.passes(new ServerboundKeepAlivePacket(42L)), "signal de vie");
        helper.assertTrue(rig.passes(new ServerboundPongPacket(7)), "pong");
        helper.assertTrue(rig.passes(new ServerboundAcceptTeleportationPacket(3)), "confirmation de teleportation");
        helper.assertTrue(rig.passes(new ServerboundResourcePackPacket(ServerboundResourcePackPacket.Action.ACCEPTED)),
                "etat du paquet de ressources");
        // Les deux autres paquets de la liste blanche sont lourds a construire : on verifie leur presence dans la liste.
        helper.assertTrue(AuthGate.ALLOWED_TYPES.contains(ServerboundClientInformationPacket.class),
                "reglages du client");
        helper.assertTrue(AuthGate.ALLOWED_TYPES.contains(ServerboundChatSessionUpdatePacket.class),
                "session de chat");
        helper.assertTrue(AuthGate.ALLOWED_TYPES.size() == 6,
                "la liste blanche ne grossit pas sans decision : " + AuthGate.ALLOWED_TYPES.size());
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void gateDropsOtherModPacketsButPassesAuthIds(GameTestHelper helper) {
        Rig rig = rig();
        ResourceLocation mod = Reference.id("main");
        helper.assertTrue(!rig.passes(payload(mod, 2)), "paquet de la protection (2)");
        helper.assertTrue(!rig.passes(payload(mod, 0)), "paquet de la protection (0)");
        helper.assertTrue(!rig.passes(payload(mod, 19)), "juste avant la plage d'authentification");
        helper.assertTrue(!rig.passes(payload(mod, 30)), "juste apres la plage d'authentification");
        helper.assertTrue(rig.passes(payload(mod, 20)), "authentification (20)");
        helper.assertTrue(rig.passes(payload(mod, 29)), "authentification (29)");
        helper.assertTrue(!rig.passes(payload(new ResourceLocation("autre", "canal"), 20)), "id 20 sur un autre canal");
        helper.assertTrue(!rig.passes(payload(new ResourceLocation("brand"), 20)), "id 20 sur minecraft:brand");
        helper.assertTrue(!rig.passes(new ServerboundCustomPayloadPacket(mod, new FriendlyByteBuf(Unpooled.buffer()))),
                "contenu vide");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void gateStopsDroppingOnceAuthenticated(GameTestHelper helper) {
        Rig rig = rig();
        Packet<?> move = new ServerboundMovePlayerPacket.Pos(1, 2, 3, true);
        helper.assertTrue(!rig.passes(move), "gelee : jete");
        rig.session().authenticate();
        helper.assertTrue(rig.passes(move), "connectee : passe");
        helper.assertTrue(rig.passes(payload(Reference.id("main"), 2)), "connectee : paquets du mod passent");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void gateCountsDroppedPackets(GameTestHelper helper) {
        EmbeddedChannel channel = new EmbeddedChannel();
        AuthSession session = new AuthSession(UUID.randomUUID(), "Alice", "1.1.1.1");
        AuthGate.install(channel, session);
        channel.writeInbound(new ServerboundMovePlayerPacket.Pos(1, 2, 3, true));
        channel.writeInbound(new ServerboundMovePlayerPacket.Pos(1, 2, 4, true));
        AuthGate gate = (AuthGate) channel.pipeline().get(AuthGate.NAME);
        helper.assertTrue(gate.dropped() == 2, "compteur : " + gate.dropped());
        helper.succeed();
    }

    /** Ce que le serveur écrit vers une session non connectée : ni message système ni chat déguisé. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void gateDropsOutgoingChatWhileFrozenAndNothingElse(GameTestHelper helper) {
        Rig rig = rig();
        var registries = helper.getLevel().registryAccess();
        ChatType.BoundNetwork bound = ChatType.bind(ChatType.CHAT, registries, Component.literal("Bob"))
                .toNetwork(registries);
        Packet<?> system = new ClientboundSystemChatPacket(Component.literal("retour admin"), false);
        Packet<?> disguised = new ClientboundDisguisedChatPacket(Component.literal("psst"), bound);
        helper.assertTrue(!leaves(rig, system), "un message système est parti vers une session non connectée");
        helper.assertTrue(!leaves(rig, disguised), "un chat déguisé est parti vers une session non connectée");
        helper.assertTrue(leaves(rig, new ClientboundKeepAlivePacket(1L)), "le signal de vie doit partir");
        rig.session().authenticate();
        helper.assertTrue(leaves(rig, system), "connectée : le message système doit partir");
        helper.assertTrue(leaves(rig, disguised), "connectée : le chat déguisé doit partir");
        helper.succeed();
    }

    /** Écrit le paquet vers le client et dit s'il a traversé le filtre. */
    private static boolean leaves(Rig rig, Packet<?> packet) {
        rig.channel().writeOutbound(packet);
        rig.channel().runPendingTasks();
        return rig.channel().readOutbound() != null;
    }

    /** Trouvé à la relecture : un paquet jeté par le filtre n'était pas libéré (fuite de tampon avant connexion). */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void droppedCustomPayloadsAreReleasedAndAuthOnesAreNot(GameTestHelper helper) {
        Rig rig = rig();
        FriendlyByteBuf foreign = new FriendlyByteBuf(Unpooled.buffer());
        foreign.writeByte(1);
        helper.assertTrue(!rig.passes(new ServerboundCustomPayloadPacket(new ResourceLocation("minecraft", "brand"), foreign)),
                "une charge étrangère a traversé le filtre");
        helper.assertTrue(foreign.refCnt() == 0, "le tampon d'un paquet jeté n'a pas été libéré (refCnt " + foreign.refCnt() + ")");

        FriendlyByteBuf ours = new FriendlyByteBuf(Unpooled.buffer());
        ours.writeByte(20);
        helper.assertTrue(rig.passes(new ServerboundCustomPayloadPacket(Reference.id("main"), ours)),
                "une demande d'authentification doit traverser");
        helper.assertTrue(ours.refCnt() == 1, "le filtre ne doit pas libérer un paquet qu'il laisse passer");
        helper.succeed();
    }
}
