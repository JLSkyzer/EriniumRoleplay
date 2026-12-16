package fr.eriniumgroup.roleplay.dev.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.eriniumgroup.roleplay.auth.AuthFeature;
import fr.eriniumgroup.roleplay.auth.AuthSession;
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
import net.minecraft.network.protocol.game.ClientboundDisconnectPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Les commandes du staff ({@code /auth}) et {@code /motdepasse}. Les comptes vivent dans un magasin en mémoire ; les
 * sessions sont ouvertes comme à l'arrivée (une adresse neuve chacune), puis libérées quand l'essai a besoin d'un joueur
 * connecté. Les mots de passe provisoires se lisent dans les arguments du message envoyé à l'auteur.
 */
@GameTestHolder("erinium_roleplay")
@PrefixGameTestTemplate(false)
public final class AuthCommandGameTests {

    private static final String TEMPLATE = "vide";
    private static final String BATCH = "auth_cmd";
    private static final BlockPos STAND = new BlockPos(2, 2, 2);
    private static final AtomicInteger NEXT_ADDRESS = new AtomicInteger();
    private static final List<SimulatedPlayer> PLAYERS = Collections.synchronizedList(new ArrayList<>());

    @BeforeBatch(batch = BATCH)
    public static void memoryStore(ServerLevel level) {
        AuthFeature.useStoreForTests(level.getServer(), AccountStore.load(Path.of("in-memory-accounts.json"),
                Runnable::run, (target, data) -> { }));
    }

    @AfterBatch(batch = BATCH)
    public static void cleanUp(ServerLevel level) {
        synchronized (PLAYERS) {
            PLAYERS.forEach(SimulatedPlayer::close);
            PLAYERS.clear();
        }
        AuthFeature.resetForTests();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 300)
    public static void createMakesAccountWithTemporaryPasswordShownOnlyToIssuer(GameTestHelper helper) {
        SimulatedPlayer issuer = staff(helper, "Staff_Cree", 3);
        SimulatedPlayer other = staff(helper, "Staff_Voisin", 3);
        run(issuer, "auth create Nouveau_Joueur");
        helper.succeedWhen(() -> {
            Account account = store(helper).find("nouveau_joueur").orElse(null);
            helper.assertTrue(account != null, "compte pas encore créé");
            helper.assertTrue(account.mustChange(), "le compte provisoire n'impose pas le changement");
            String password = shownPassword(issuer);
            helper.assertTrue(password != null && password.length() == 12, "mot de passe provisoire absent ou mal formé : " + password);
            helper.assertTrue(PasswordHasher.verify(password.toCharArray(), account.hash()),
                    "le mot de passe affiché n'ouvre pas le compte");
            helper.assertTrue(shownPassword(other) == null, "le mot de passe est arrivé à un autre opérateur");
        });
    }

    @GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 300)
    public static void resetKeepsAccountAndKicksSession(GameTestHelper helper) {
        SimulatedPlayer issuer = staff(helper, "Staff_Remet", 3);
        createAccount(helper, "Cible_Remise", "Ancien-mdp-2026");
        Account before = store(helper).find("cible_remise").orElseThrow();
        SimulatedPlayer target = staff(helper, "Cible_Remise", 0);
        run(issuer, "auth reset Cible_Remise");
        helper.succeedWhen(() -> {
            Account after = store(helper).find("cible_remise").orElse(null);
            helper.assertTrue(after != null && after.createdAt() == before.createdAt(), "le compte a disparu ou changé d'identité");
            helper.assertTrue(after.mustChange(), "la remise n'impose pas un nouveau mot de passe");
            helper.assertFalse(PasswordHasher.verify("Ancien-mdp-2026".toCharArray(), after.hash()), "l'ancien mot de passe ouvre encore le compte");
            String password = shownPassword(issuer);
            helper.assertTrue(password != null && PasswordHasher.verify(password.toCharArray(), after.hash()),
                    "le mot de passe affiché n'ouvre pas le compte");
            helper.assertFalse(target.received(ClientboundDisconnectPacket.class).isEmpty(), "la session en cours n'a pas été fermée");
        });
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void unlockClearsLock(GameTestHelper helper) {
        SimulatedPlayer issuer = staff(helper, "Staff_Debloque", 3);
        var policy = AuthFeature.policyForTests(helper.getLevel().getServer());
        for (int i = 0; i < 5; i++) {
            policy.failure("verrouille_un", "10.99.0.1");
        }
        helper.assertFalse(policy.canTry("verrouille_un", "10.99.0.1").allowed(), "le verrou n'est pas posé : essai invalide");
        run(issuer, "auth unlock Verrouille_Un");
        helper.assertTrue(policy.canTry("verrouille_un", "10.99.0.1").allowed(), "le verrou est resté");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void commandsRefusedBelowLevel3(GameTestHelper helper) {
        SimulatedPlayer moderator = staff(helper, "Staff_Niveau2", 2);
        run(moderator, "auth create Refuse_Niveau");
        run(moderator, "auth reset Refuse_Niveau");
        run(moderator, "auth unlock Refuse_Niveau");
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(store(helper).find("refuse_niveau").isEmpty(), "un opérateur de niveau 2 a créé un compte");
            helper.assertTrue(shownPassword(moderator) == null, "un mot de passe a été montré à un niveau 2");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void commandsRefusedForFrozenOp(GameTestHelper helper) {
        SimulatedPlayer frozenOp = joined(helper, "Staff_Gele", 3);
        run(frozenOp, "auth create Refuse_Gele");
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(store(helper).find("refuse_gele").isEmpty(), "un opérateur non connecté a créé un compte");
            helper.assertTrue(shownPassword(frozenOp) == null, "un mot de passe a été montré à un opérateur gelé");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void motdepasseRefusedWhenNotAuthenticated(GameTestHelper helper) {
        SimulatedPlayer frozen = joined(helper, "Joueur_Gele_Mdp", 0);
        run(frozen, "motdepasse");
        helper.assertTrue(states(frozen).stream().noneMatch(s -> "change".equals(s.get("phase").getAsString())),
                "un joueur non connecté a ouvert le changement de mot de passe");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void motdepasseSendsChangeMode(GameTestHelper helper) {
        SimulatedPlayer player = staff(helper, "Joueur_Mdp", 0);
        run(player, "motdepasse");
        helper.assertTrue(states(player).stream().anyMatch(s -> "change".equals(s.get("phase").getAsString())),
                "la page de changement n'a pas été demandée : " + states(player));
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 300)
    public static void auditLogLinesNeverContainPassword(GameTestHelper helper) {
        List<String> lines = Collections.synchronizedList(new ArrayList<>());
        AbstractAppender appender = new AbstractAppender("erinium-audit-test", null, null, true, Property.EMPTY_ARRAY) {
            @Override
            public void append(LogEvent event) {
                lines.add(event.getMessage().getFormattedMessage());
            }
        };
        appender.start();
        org.apache.logging.log4j.core.Logger root = (org.apache.logging.log4j.core.Logger) LogManager.getRootLogger();
        root.addAppender(appender);
        SimulatedPlayer issuer = staff(helper, "Staff_Journal", 3);
        run(issuer, "auth create Journal_Un");
        helper.succeedWhen(() -> {
            try {
                String password = shownPassword(issuer);
                helper.assertTrue(password != null, "pas de mot de passe montré");
                helper.assertTrue(lines.stream().anyMatch(l -> l.contains("Staff_Journal") && l.contains("Journal_Un")),
                        "aucune ligne d'audit (auteur + pseudo) dans le journal : " + lines.size() + " lignes");
                helper.assertTrue(lines.stream().noneMatch(l -> l.contains(password)),
                        "le mot de passe provisoire est dans le journal");
            } finally {
                root.removeAppender(appender);
            }
        });
    }

    /** Trouvé par le banc en jeu : un mot de passe faux fermait la page du changement volontaire, sans message. */
    @GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 300)
    public static void wrongPasswordOnVoluntaryChangeKeepsThePageOpenWithTheError(GameTestHelper helper) {
        createAccount(helper, "Change_Faux", "Ancien-mdp-2026");
        SimulatedPlayer player = staff(helper, "Change_Faux", 0);
        AuthFeature.requestForTests(player, new AuthRequestPacket(AuthRequestPacket.Action.CHANGE,
                "Mauvais-mdp-1".toCharArray(), "Nouveau-mdp-77".toCharArray()));
        helper.succeedWhen(() -> {
            List<JsonObject> states = states(player);
            JsonObject last = states.get(states.size() - 1);
            helper.assertTrue(last.has("result") && "BAD_CREDENTIALS".equals(last.get("result").getAsString()),
                    "le refus n'est pas arrivé à la page : " + last);
            helper.assertTrue("change".equals(last.get("phase").getAsString()) && last.get("free").getAsBoolean(),
                    "la page de changement n'est pas restée ouverte : " + last);
        });
    }

    @GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 300)
    public static void voluntaryChangeWithTheRightPasswordClosesThePage(GameTestHelper helper) {
        createAccount(helper, "Change_Bon", "Ancien-mdp-2026");
        SimulatedPlayer player = staff(helper, "Change_Bon", 0);
        AuthFeature.requestForTests(player, new AuthRequestPacket(AuthRequestPacket.Action.CHANGE,
                "Ancien-mdp-2026".toCharArray(), "Nouveau-mdp-77".toCharArray()));
        helper.succeedWhen(() -> {
            Account account = store(helper).find("change_bon").orElseThrow();
            helper.assertTrue(PasswordHasher.verify("Nouveau-mdp-77".toCharArray(), account.hash()), "mot de passe pas changé");
            List<JsonObject> states = states(player);
            helper.assertTrue("done".equals(states.get(states.size() - 1).get("phase").getAsString()),
                    "la page ne s'est pas fermée : " + states);
        });
    }

    /** Trouvé à la relecture : aucune limite de demandes par session (chaque excès coûtait un paquet d'état). */
    @GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 300)
    public static void aSessionSendingTooManyRequestsIsDisconnected(GameTestHelper helper) {
        SimulatedPlayer player = joined(helper, "Inonde", 0);
        for (int i = 0; i <= AuthSession.MAX_REQUESTS + 1; i++) {
            AuthFeature.requestForTests(player, new AuthRequestPacket(AuthRequestPacket.Action.LOGIN,
                    "Mauvais-mdp-1".toCharArray(), new char[0]));
        }
        helper.succeedWhen(() -> helper.assertFalse(player.received(ClientboundDisconnectPacket.class).isEmpty(),
                "la session qui inonde le serveur de demandes n'a pas été renvoyée"));
    }

    // ------------------------------------------------------------------------------------------------ aides

    private static AccountStore store(GameTestHelper helper) {
        return AuthFeature.storeForTests(helper.getLevel().getServer());
    }

    /** Un joueur en session gelée, sur une adresse à lui : le plafond par adresse ne gêne pas les essais voisins. */
    private static SimulatedPlayer joined(GameTestHelper helper, String name, int level) {
        SimulatedPlayer player = SimulatedPlayer.join(helper, name, STAND, level);
        PLAYERS.add(player);
        AuthFeature.begin(player.connection.connection, player, "10.60." + NEXT_ADDRESS.incrementAndGet() + ".1");
        return player;
    }

    /** Un joueur connecté. */
    private static SimulatedPlayer staff(GameTestHelper helper, String name, int level) {
        SimulatedPlayer player = joined(helper, name, level);
        AuthFeature.release(player);
        return player;
    }

    private static void createAccount(GameTestHelper helper, String name, String password) {
        AccountStore store = store(helper);
        helper.assertTrue(store.reserve(name), "pseudo déjà pris dans le magasin de test : " + name);
        store.commit(new Account(name, PasswordHasher.hash(password.toCharArray(), 1000), System.currentTimeMillis(), false));
    }

    private static void run(SimulatedPlayer player, String line) {
        player.server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), line);
    }

    /** Le mot de passe provisoire montré à ce joueur : le second argument du message de création ou de remise, ou {@code null}. */
    private static String shownPassword(SimulatedPlayer player) {
        for (ClientboundSystemChatPacket packet : player.received(ClientboundSystemChatPacket.class)) {
            Component content = packet.content();
            if (content.getContents() instanceof TranslatableContents translatable
                    && translatable.getKey().startsWith("auth.cmd.")
                    && translatable.getArgs().length >= 2 && translatable.getArgs()[1] instanceof String secret) {
                return secret;
            }
        }
        return null;
    }

    private static List<JsonObject> states(SimulatedPlayer player) {
        return player.received(ClientboundCustomPayloadPacket.class).stream()
                .filter(packet -> packet.getIdentifier().equals(Reference.id("main")))
                .map(ClientboundCustomPayloadPacket::getData)
                .filter(data -> data.readUnsignedByte() == 21)
                .map(data -> JsonParser.parseString(AuthStatePacket.decode(data).json()).getAsJsonObject())
                .toList();
    }
}
