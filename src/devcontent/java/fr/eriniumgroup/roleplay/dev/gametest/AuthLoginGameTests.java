package fr.eriniumgroup.roleplay.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.eriniumgroup.roleplay.auth.AuthConfig;
import fr.eriniumgroup.roleplay.auth.AuthFeature;
import fr.eriniumgroup.roleplay.auth.data.Account;
import fr.eriniumgroup.roleplay.auth.data.AccountStore;
import fr.eriniumgroup.roleplay.auth.data.PasswordHasher;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundDisconnectPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.UUID;

/**
 * L'arrivée d'un joueur quand le module est actif : refus à la porte, gel à l'entrée, aucune écriture des données d'un
 * joueur gelé. Le lot force le module en marche ({@code ON}) et lui donne un magasin de comptes en mémoire ; le lot
 * voisin vérifie que, laissé à la configuration, le module reste éteint sur un serveur de test.
 */
@GameTestHolder("erinium_roleplay")
@PrefixGameTestTemplate(false)
public final class AuthLoginGameTests {

    private static final String TEMPLATE = "vide";
    private static final String BATCH = "auth_login";
    private static final String BATCH_OFF = "auth_login_off";
    private static final BlockPos STAND = new BlockPos(2, 2, 2);
    private static final SocketAddress ADDRESS = new InetSocketAddress("10.50.0.1", 25565);

    @BeforeBatch(batch = BATCH)
    public static void moduleOn(ServerLevel level) {
        AuthConfig.forceForTests(true);
        AuthFeature.useStoreForTests(level.getServer(), AccountStore.load(Path.of("in-memory-accounts.json"),
                Runnable::run, (target, data) -> { }));
    }

    @AfterBatch(batch = BATCH)
    public static void moduleBackToConfiguration(ServerLevel level) {
        AuthConfig.forceForTests(null);
        AuthFeature.resetForTests();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void invalidNameRefused(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        for (String bad : new String[] {"ab", "nom avec espace", "Trop_long_pour_minecraft", "été_ça"}) {
            helper.assertTrue("auth.refuse.invalid_name".equals(key(server.getPlayerList().canPlayerLogin(ADDRESS, profile(bad)))),
                    "pseudo invalide non refusé par le mod : " + bad);
        }
        helper.assertTrue(AuthFeature.refusal(server, profile("Valide_1")).isEmpty(), "pseudo valide refusé");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void loginRefusedWhenCaseDiffers(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        createAccount(helper, "Alice_Casse");
        helper.assertTrue("auth.refuse.case".equals(key(server.getPlayerList().canPlayerLogin(ADDRESS, profile("alice_casse")))),
                "« alice_casse » accepté alors que le compte est « Alice_Casse »");
        helper.assertTrue("auth.refuse.case".equals(key(server.getPlayerList().canPlayerLogin(ADDRESS, profile("ALICE_CASSE")))),
                "« ALICE_CASSE » accepté");
        helper.assertTrue(AuthFeature.refusal(server, profile("Alice_Casse")).isEmpty(), "le pseudo exact est refusé");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void loginRefusedForNameOfAuthenticatedPlayer(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        GameProfile owner = profile("Proprio_Connecte");
        try (SimulatedPlayer player = SimulatedPlayer.rejoin(helper, owner, STAND)) {
            AuthFeature.release(player);
            helper.assertTrue("auth.refuse.online".equals(key(server.getPlayerList().canPlayerLogin(ADDRESS, owner))),
                    "le doublon d'un joueur connecté est accepté (il le renverrait)");
            helper.assertTrue("auth.refuse.online".equals(key(server.getPlayerList().canPlayerLogin(ADDRESS,
                    profile("PROPRIO_CONNECTE")))), "la même identité sous une autre casse est acceptée");
            helper.assertTrue(player.received(ClientboundDisconnectPacket.class).isEmpty(),
                    "le joueur connecté a été renvoyé");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void unauthenticatedSquatterIsReplacedByRealOwner(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        GameProfile owner = profile("Proprio_Vrai");
        try (SimulatedPlayer squatter = SimulatedPlayer.rejoin(helper, owner, STAND)) {
            helper.assertTrue(AuthFeature.frozen(squatter), "le squatteur n'est pas gelé");
            helper.assertTrue(AuthFeature.refusal(server, owner).isEmpty(),
                    "un squatteur non connecté bloque le vrai propriétaire");
            // La suite vanilla de la connexion : le joueur en place avec cet identifiant est renvoyé.
            server.getPlayerList().getPlayerForLogin(owner);
            helper.assertFalse(squatter.received(ClientboundDisconnectPacket.class).isEmpty(),
                    "le squatteur n'a pas été renvoyé");
        }
        try (SimulatedPlayer real = SimulatedPlayer.rejoin(helper, owner, STAND)) {
            helper.assertTrue(AuthFeature.frozen(real), "le vrai propriétaire arrive libre, sans mot de passe");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void newPlayerIsFrozenAtArrivalWhenModuleActive(GameTestHelper helper) {
        try (SimulatedPlayer player = SimulatedPlayer.join(helper, "Arrivee_Gelee", STAND)) {
            helper.assertTrue(AuthFeature.frozen(player), "le nouvel arrivant n'est pas gelé");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void savingFrozenPlayerWritesNothing(GameTestHelper helper) throws IOException {
        MinecraftServer server = helper.getLevel().getServer();
        GameProfile owner = profile("Sauvegarde_Gel");
        Path file = server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(owner.getId() + ".dat");
        try {
            // 1. Le vrai propriétaire joue, change quelque chose, et ses données sont écrites.
            byte[] original;
            try (SimulatedPlayer real = SimulatedPlayer.rejoin(helper, owner, STAND)) {
                AuthFeature.release(real);
                real.getPersistentData().putString("erinium_test", "donnee-du-proprietaire");
                real.setHealth(7.0F);
                server.getPlayerList().saveAll();
            }
            original = Files.readAllBytes(file);
            // 2. Un squatteur prend le pseudo, abîme tout ce qu'il peut, et on force toutes les sauvegardes.
            try (SimulatedPlayer squatter = SimulatedPlayer.rejoin(helper, owner, STAND)) {
                helper.assertTrue(AuthFeature.frozen(squatter), "le squatteur n'est pas gelé");
                squatter.getPersistentData().putString("erinium_test", "ecrase-par-le-squatteur");
                squatter.setHealth(1.0F);
                server.getPlayerList().saveAll();
                helper.assertTrue(Arrays.equals(original, Files.readAllBytes(file)),
                        "la sauvegarde générale a écrit les données d'un joueur gelé");
                // 3. Libéré, le même joueur est sauvegardé normalement : le test mesure bien l'écriture.
                AuthFeature.release(squatter);
                server.getPlayerList().saveAll();
                helper.assertFalse(Arrays.equals(original, Files.readAllBytes(file)),
                        "un joueur libéré n'est pas sauvegardé");
            }
        } finally {
            Files.deleteIfExists(file);
            Files.deleteIfExists(file.resolveSibling(owner.getId() + ".dat_old"));
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH_OFF)
    public static void newPlayerIsNotFrozenWhenModuleInactive(GameTestHelper helper) {
        helper.assertFalse(AuthConfig.active(helper.getLevel().getServer()),
                "un serveur de test (non dédié) ne doit pas activer le module tout seul");
        try (SimulatedPlayer player = SimulatedPlayer.join(helper, "Arrivee_Libre", STAND)) {
            helper.assertFalse(AuthFeature.frozen(player), "module inactif : le joueur est gelé");
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------------------------------ aides

    /** La clé de traduction d'un refus, ou « » : le mod décide, quelle que soit la place disponible sur le serveur de test. */
    private static String key(Component refusal) {
        return refusal != null && refusal.getContents() instanceof TranslatableContents translatable
                ? translatable.getKey() : "";
    }

    private static GameProfile profile(String name) {
        return new GameProfile(UUID.nameUUIDFromBytes(("erinium-auth-test:" + name).getBytes()), name);
    }

    /** Un compte directement dans le magasin du lot, avec peu d'itérations : seul le nom compte ici. */
    private static void createAccount(GameTestHelper helper, String name) {
        AccountStore store = AuthFeature.storeForTests(helper.getLevel().getServer());
        helper.assertTrue(store.reserve(name), "pseudo déjà pris dans le magasin de test : " + name);
        store.commit(new Account(name, PasswordHasher.hash("Zq7!kxP2-test".toCharArray(), 1000),
                System.currentTimeMillis(), false));
    }
}
