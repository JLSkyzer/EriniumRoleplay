package fr.eriniumgroup.roleplay.dev.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import fr.eriniumgroup.roleplay.auth.AuthConfig;
import fr.eriniumgroup.roleplay.auth.AuthFeature;
import fr.eriniumgroup.roleplay.auth.data.Account;
import fr.eriniumgroup.roleplay.auth.data.AccountStore;
import fr.eriniumgroup.roleplay.auth.data.PasswordHasher;
import fr.eriniumgroup.roleplay.auth.network.AuthRequestPacket;
import fr.eriniumgroup.roleplay.auth.network.AuthStatePacket;
import fr.eriniumgroup.roleplay.core.Reference;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.players.IpBanListEntry;
import net.minecraft.server.players.UserBanListEntry;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * La reconnexion sans mot de passe par adresse, sur un vrai serveur : un joueur à connexion en mémoire qui annonce
 * l'adresse voulue (plages réservées à la documentation, jamais celles de la machine). Les essais du lot tournent
 * ensemble : chacun a son pseudo et son adresse.
 */
@GameTestHolder("erinium_roleplay")
@PrefixGameTestTemplate(false)
public final class AuthRememberGameTests {

    private static final String TEMPLATE = "vide";
    private static final String BATCH = "auth_remember";
    private static final BlockPos STAND = new BlockPos(2, 2, 2);
    private static final String PASSWORD = "Zq7!kxP2-retour";

    @BeforeBatch(batch = BATCH)
    public static void moduleOn(ServerLevel level) {
        AuthConfig.forceForTests(true);
        AuthFeature.useStoreForTests(level.getServer(), AccountStore.load(Path.of("in-memory-remember.json"),
                Runnable::run, (target, data) -> { }));
    }

    @AfterBatch(batch = BATCH)
    public static void moduleBackToConfiguration(ServerLevel level) {
        AuthConfig.forceForTests(null);
        AuthFeature.resetForTests();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 600)
    public static void aPasswordThenTheSameAddressNeedsNoPassword(GameTestHelper helper) {
        GameProfile owner = createAccount(helper, "Retour_Meme");
        SocketAddress home = address("203.0.113.10");
        List<String> modLines = Collections.synchronizedList(new ArrayList<>());
        AbstractAppender appender = modLog(modLines);
        SimulatedPlayer first = SimulatedPlayer.rejoin(helper, owner, STAND, home);
        helper.assertTrue(AuthFeature.frozen(first), "la première arrivée doit demander le mot de passe");
        login(first);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertFalse(AuthFeature.frozen(first), "pas encore connecté"))
                .thenExecute(() -> {
                    first.close();
                    try (SimulatedPlayer again = SimulatedPlayer.rejoin(helper, owner, STAND, home)) {
                        helper.assertFalse(AuthFeature.frozen(again), "le mot de passe est redemandé à la même adresse");
                        helper.assertTrue(said(again, "auth.remember.resumed"), "le joueur n'est pas prévenu");
                        helper.assertTrue(states(again).isEmpty(), "une page de mot de passe a été demandée");
                    } finally {
                        stopLog(appender);
                    }
                    helper.assertTrue(modLines.stream().anyMatch(line -> line.contains("Retour_Meme")),
                            "aucune ligne du mod au journal : l'essai ne prouve rien");
                    helper.assertTrue(modLines.stream().noneMatch(line -> line.contains("203.0.113.")),
                            "une adresse complète est au journal du mod");
                })
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 600)
    public static void anotherLoopbackOrUnknownAddressAsksThePassword(GameTestHelper helper) {
        GameProfile owner = createAccount(helper, "Retour_Autre");
        GameProfile local = createAccount(helper, "Retour_Local");
        SimulatedPlayer first = SimulatedPlayer.rejoin(helper, owner, STAND, address("203.0.113.20"));
        SimulatedPlayer looped = SimulatedPlayer.rejoin(helper, local, STAND, address("127.0.0.1"));
        login(first);
        login(looped);
        helper.startSequence()
                .thenWaitUntil(() -> {
                    helper.assertFalse(AuthFeature.frozen(first), "pas encore connecté");
                    helper.assertFalse(AuthFeature.frozen(looped), "pas encore connecté (boucle locale)");
                })
                .thenExecute(() -> {
                    first.close();
                    looped.close();
                    assertAsked(helper, owner, address("203.0.113.21"), "une autre adresse est entrée sans mot de passe");
                    assertAsked(helper, owner, null, "une adresse inconnue est entrée sans mot de passe");
                    assertAsked(helper, local, address("127.0.0.1"), "la boucle locale est entrée sans mot de passe");
                })
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 600)
    public static void deconnexionForgetsTheAddress(GameTestHelper helper) {
        GameProfile owner = createAccount(helper, "Retour_Oubli");
        SocketAddress home = address("203.0.113.30");
        SimulatedPlayer first = SimulatedPlayer.rejoin(helper, owner, STAND, home);
        // Un joueur gelé n'a pas la commande : rien à oublier à sa place.
        run(first, "deconnexion");
        helper.assertFalse(said(first, "auth.cmd.logout.ok"), "un joueur non connecté a lancé /deconnexion");
        login(first);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertFalse(AuthFeature.frozen(first), "pas encore connecté"))
                .thenExecute(() -> {
                    helper.assertTrue(account(helper, owner).remembered() != null, "aucune adresse retenue : essai invalide");
                    run(first, "deconnexion");
                })
                .thenWaitUntil(() -> helper.assertTrue(said(first, "auth.cmd.logout.ok"), "pas de réponse"))
                .thenExecute(() -> {
                    helper.assertTrue(account(helper, owner).remembered() == null, "l'adresse est restée");
                    helper.assertFalse(AuthFeature.frozen(first), "/deconnexion ne gèle pas la session en cours");
                    first.close();
                    assertAsked(helper, owner, home, "après /deconnexion, entré sans mot de passe");
                })
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 600)
    public static void aStaffResetForgetsTheAddress(GameTestHelper helper) {
        GameProfile owner = createAccount(helper, "Retour_Remis");
        SocketAddress home = address("203.0.113.40");
        SimulatedPlayer first = SimulatedPlayer.rejoin(helper, owner, STAND, home);
        login(first);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertFalse(AuthFeature.frozen(first), "pas encore connecté"))
                .thenExecute(() -> {
                    first.close();
                    MinecraftServer server = helper.getLevel().getServer();
                    server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),
                            "auth reset Retour_Remis");
                })
                .thenWaitUntil(() -> helper.assertTrue(account(helper, owner).mustChange(), "remise pas encore faite"))
                .thenExecute(() -> {
                    helper.assertTrue(account(helper, owner).remembered() == null, "l'adresse a survécu à la remise");
                    assertAsked(helper, owner, home, "après /auth reset, entré sans mot de passe");
                })
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 600)
    public static void aBanStillKeepsARememberedPlayerOut(GameTestHelper helper) {
        GameProfile owner = createAccount(helper, "Retour_Banni");
        SocketAddress home = address("203.0.113.50");
        SimulatedPlayer first = SimulatedPlayer.rejoin(helper, owner, STAND, home);
        login(first);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertFalse(AuthFeature.frozen(first), "pas encore connecté"))
                .thenExecute(() -> {
                    first.close();
                    MinecraftServer server = helper.getLevel().getServer();
                    var names = server.getPlayerList().getBans();
                    var addresses = server.getPlayerList().getIpBans();
                    try {
                        names.add(new UserBanListEntry(owner));
                        helper.assertTrue("multiplayer.disconnect.banned.reason"
                                        .equals(key(server.getPlayerList().canPlayerLogin(home, owner))),
                                "un pseudo banni n'est pas refusé à la porte");
                        names.remove(owner);
                        addresses.add(new IpBanListEntry("203.0.113.50"));
                        helper.assertTrue("multiplayer.disconnect.banned_ip.reason"
                                        .equals(key(server.getPlayerList().canPlayerLogin(home, owner))),
                                "une adresse bannie n'est pas refusée à la porte");
                    } finally {
                        names.remove(owner);
                        addresses.remove("203.0.113.50");
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 600)
    public static void anAddressSharedByTwoAccountsAsksThemBoth(GameTestHelper helper) {
        GameProfile one = createAccount(helper, "Retour_Foyer_A");
        GameProfile two = createAccount(helper, "Retour_Foyer_B");
        SocketAddress home = address("203.0.113.60");
        SimulatedPlayer first = SimulatedPlayer.rejoin(helper, one, STAND, home);
        login(first);
        SimulatedPlayer[] second = new SimulatedPlayer[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertFalse(AuthFeature.frozen(first), "pas encore connecté"))
                .thenExecute(() -> {
                    second[0] = SimulatedPlayer.rejoin(helper, two, STAND, home);
                    helper.assertTrue(AuthFeature.frozen(second[0]), "le second compte entre sans mot de passe");
                    login(second[0]);
                })
                .thenWaitUntil(() -> helper.assertTrue(account(helper, two).remembered() != null,
                        "le second compte n'est pas encore connecté"))
                .thenExecute(() -> {
                    first.close();
                    second[0].close();
                    assertAsked(helper, one, home, "adresse partagée : le premier entre sans mot de passe");
                    assertAsked(helper, two, home, "adresse partagée : le second entre sans mot de passe");
                })
                .thenSucceed();
    }

    // ------------------------------------------------------------------------------------------------ aides

    private static SocketAddress address(String host) {
        return new InetSocketAddress(host, 40000);
    }

    /** Une arrivée qui doit demander le mot de passe ({@code address} nulle : l'adresse d'essai, qui n'en est pas une). */
    private static void assertAsked(GameTestHelper helper, GameProfile profile, SocketAddress address, String failure) {
        try (SimulatedPlayer player = address == null ? SimulatedPlayer.rejoin(helper, profile, STAND)
                : SimulatedPlayer.rejoin(helper, profile, STAND, address)) {
            helper.assertTrue(AuthFeature.frozen(player), failure);
        }
    }

    private static GameProfile createAccount(GameTestHelper helper, String name) {
        AccountStore store = AuthFeature.storeForTests(helper.getLevel().getServer());
        helper.assertTrue(store.reserve(name), "pseudo déjà pris dans le magasin de test : " + name);
        store.commit(new Account(name, PasswordHasher.hash(PASSWORD.toCharArray(), 1000), System.currentTimeMillis(), false));
        return new GameProfile(UUID.nameUUIDFromBytes(("erinium-remember:" + name).getBytes()), name);
    }

    private static Account account(GameTestHelper helper, GameProfile profile) {
        return AuthFeature.storeForTests(helper.getLevel().getServer())
                .find(profile.getName().toLowerCase(java.util.Locale.ROOT)).orElseThrow();
    }

    private static void login(SimulatedPlayer player) {
        AuthFeature.requestForTests(player, new AuthRequestPacket(AuthRequestPacket.Action.LOGIN,
                PASSWORD.toCharArray(), new char[0]));
    }

    private static void run(SimulatedPlayer player, String line) {
        player.server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), line);
    }

    private static String key(Component component) {
        return component != null && component.getContents() instanceof TranslatableContents translatable
                ? translatable.getKey() : "";
    }

    private static boolean said(SimulatedPlayer player, String expected) {
        return player.received(ClientboundSystemChatPacket.class).stream()
                .anyMatch(packet -> expected.equals(key(packet.content())));
    }

    private static List<JsonObject> states(SimulatedPlayer player) {
        return player.received(ClientboundCustomPayloadPacket.class).stream()
                .filter(packet -> packet.getIdentifier().equals(Reference.id("main")))
                .map(ClientboundCustomPayloadPacket::getData)
                .filter(data -> data.readUnsignedByte() == 21)
                .map(data -> JsonParser.parseString(AuthStatePacket.decode(data).json()).getAsJsonObject())
                .toList();
    }

    /** Les lignes que le mod écrit au journal (celles de Minecraft, qui cite les adresses, ne sont pas les nôtres). */
    private static AbstractAppender modLog(List<String> lines) {
        AbstractAppender appender = new AbstractAppender("erinium-remember-" + lines.hashCode() + System.nanoTime(),
                null, null, true, Property.EMPTY_ARRAY) {
            @Override
            public void append(LogEvent event) {
                if (Reference.LOGGER.getName().equals(event.getLoggerName())) {
                    lines.add(event.getMessage().getFormattedMessage());
                }
            }
        };
        appender.start();
        ((org.apache.logging.log4j.core.Logger) LogManager.getRootLogger()).addAppender(appender);
        return appender;
    }

    private static void stopLog(AbstractAppender appender) {
        ((org.apache.logging.log4j.core.Logger) LogManager.getRootLogger()).removeAppender(appender);
    }
}
