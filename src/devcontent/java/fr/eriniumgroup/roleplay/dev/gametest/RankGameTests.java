package fr.eriniumgroup.roleplay.dev.gametest;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.tree.CommandNode;
import fr.eriniumgroup.roleplay.character.CharacterConfig;
import fr.eriniumgroup.roleplay.character.CharacterService;
import fr.eriniumgroup.roleplay.character.CharacterService.Stage;
import fr.eriniumgroup.roleplay.character.appearance.Catalog;
import fr.eriniumgroup.roleplay.core.Reference;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeLocalPlayer;
import fr.eriniumgroup.roleplay.protection.logic.PageRules;
import fr.eriniumgroup.roleplay.protection.page.RegionPageState;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * Les droits par le mod de rangs, réglés par ses vraies commandes ({@code /rank}). Sans le mod (lancement
 * {@code -PsansRangs}), ces essais passent sans rien vérifier et le disent au journal ; les droits par niveau d'opérateur
 * sont couverts par les autres essais.
 */
@GameTestHolder("erinium_roleplay")
@PrefixGameTestTemplate(false)
public final class RankGameTests {

    private static final String TEMPLATE = "vide";
    private static final String BATCH = "rangs";
    private static final BlockPos STAND = new BlockPos(2, 2, 2);

    @BeforeBatch(batch = BATCH)
    public static void moduleOn(ServerLevel level) {
        CharacterConfig.forceForTests(true);
    }

    @AfterBatch(batch = BATCH)
    public static void moduleBackToConfiguration(ServerLevel level) {
        CharacterConfig.forceForTests(null);
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void aRankNodeOpensOneStaffCommand(GameTestHelper helper) {
        if (withoutRanks(helper)) {
            return;
        }
        try (SimulatedPlayer player = SimulatedPlayer.join(helper, "Rang_Commande", STAND)) {
            helper.assertFalse(may(player, "wipe"), "un joueur sans droit peut /wipe");
            grant(helper, player, "erinium_roleplay.character.wipe", "true");
            helper.assertTrue(may(player, "wipe"), "le nœud n'ouvre pas /wipe");
            helper.assertFalse(may(player, "adminskin"), "le nœud de /wipe ouvre aussi /adminskin");
            helper.assertFalse(may(player, "personnage"), "le nœud de /wipe ouvre aussi /personnage");
            grant(helper, player, "erinium_roleplay.character.card", "true");
            helper.assertTrue(may(player, "personnage", "carte"), "le nœud n'ouvre pas /personnage carte");
            helper.assertFalse(may(player, "personnage", "emplacements"), "la carte ouvre aussi les emplacements");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void aRankNodeSetToFalseRemovesAnOperatorRight(GameTestHelper helper) {
        if (withoutRanks(helper)) {
            return;
        }
        try (SimulatedPlayer op = SimulatedPlayer.join(helper, "Rang_Retrait", STAND, 3)) {
            helper.assertTrue(may(op, "adminskin") && may(op, "auth", "reset") && may(op, "rg"), "opérateur sans ses droits");
            grant(helper, op, "erinium_roleplay.character.adminskin", "false");
            grant(helper, op, "erinium_roleplay.auth.reset", "false");
            grant(helper, op, "erinium_roleplay.region.command", "false");
            helper.assertFalse(may(op, "adminskin"), "/adminskin reste ouvert");
            helper.assertFalse(may(op, "auth", "reset"), "/auth reset reste ouvert");
            helper.assertFalse(may(op, "rg"), "/rg reste ouvert");
            helper.assertTrue(may(op, "wipe") && may(op, "auth", "create"), "les autres droits sont partis aussi");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void aRankNodeOpensTheAuthCommandAlone(GameTestHelper helper) {
        if (withoutRanks(helper)) {
            return;
        }
        try (SimulatedPlayer player = SimulatedPlayer.join(helper, "Rang_Auth", STAND)) {
            helper.assertFalse(may(player, "auth"), "un joueur sans droit peut /auth");
            grant(helper, player, "erinium_roleplay.auth.unlock", "true");
            helper.assertTrue(may(player, "auth") && may(player, "auth", "unlock"), "le nœud n'ouvre pas /auth unlock");
            helper.assertFalse(may(player, "auth", "reset"), "unlock ouvre aussi reset");
            helper.assertFalse(may(player, "auth", "create"), "unlock ouvre aussi create");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void rankNodesDriveRegionRights(GameTestHelper helper) {
        if (withoutRanks(helper)) {
            return;
        }
        try (SimulatedPlayer player = SimulatedPlayer.join(helper, "Rang_Zones", STAND)) {
            helper.assertFalse(ForgeLocalPlayer.of(player).hasPermission("worldguard.region.view"), "droit déjà là");
            helper.assertTrue(RegionPageState.role(player) == PageRules.Role.OWNER, "cadastre ouvert en staff");
            grant(helper, player, "worldguard.region.view", "true");
            grant(helper, player, "erinium_roleplay.region.staff", "true");
            helper.assertTrue(ForgeLocalPlayer.of(player).hasPermission("worldguard.region.view"), "nœud ignoré");
            helper.assertFalse(ForgeLocalPlayer.of(player).hasPermission("worldguard.region.define.ici"),
                    "un nœud en ouvre un autre");
            helper.assertTrue(RegionPageState.role(player) == PageRules.Role.STAFF, "cadastre : toujours propriétaire");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void aRankIsAGroupOfARegion(GameTestHelper helper) {
        if (withoutRanks(helper)) {
            return;
        }
        try (SimulatedPlayer player = SimulatedPlayer.join(helper, "Rang_Groupe", STAND);
             RegionFixture fixture = RegionFixture.define(helper, "essai_rang_groupe", BlockPos.ZERO, STAND)) {
            fixture.region().getMembers().addGroup("essai_vip");
            helper.assertFalse(fixture.region().isMember(ForgeLocalPlayer.of(player)), "membre sans le rang");
            console(helper, "rank create essai_vip");
            console(helper, "rank give " + select(player) + " essai_vip");
            helper.assertTrue(fixture.region().isMember(ForgeLocalPlayer.of(player)), "le rang ne fait pas le groupe");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void aRankGrantsMoreCharacterSlots(GameTestHelper helper) {
        if (withoutRanks(helper)) {
            return;
        }
        GameProfile profile = new GameProfile(UUID.randomUUID(), "Rang_Places");
        try (SimulatedPlayer player = SimulatedPlayer.rejoin(helper, profile, STAND)) {
            CharacterService.handle(player, "{\"a\":\"create\",\"appearance\":"
                    + Catalog.get().random("m", new java.util.Random(7)).toJson()
                    + ",\"identity\":{\"first_name\":\"Rang\",\"last_name\":\"Places\",\"birth_date\":\"1990-01-01\","
                    + "\"birth_place\":\"Colorado\",\"height\":180}}");
            helper.assertTrue(CharacterService.stage(player) == Stage.PLAYING, "création refusée");
            grant(helper, player, "erinium_roleplay.character.slots", "3");
        }
        try (SimulatedPlayer player = SimulatedPlayer.rejoin(helper, profile, STAND)) {
            helper.assertTrue(CharacterService.stage(player) == Stage.CHOOSING,
                    "un seul emplacement malgré le rang : " + CharacterService.stage(player));
            CharacterService.handle(player, "{\"a\":\"new\"}");
            helper.assertTrue(CharacterService.stage(player) == Stage.CREATING, "deuxième personnage refusé");
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------------------------------ aides

    private static boolean withoutRanks(GameTestHelper helper) {
        if (ModList.get().isLoaded("erinium_rank_renewed")) {
            return false;
        }
        Reference.LOGGER.warn("Essai des rangs non vérifié : erinium_rank_renewed absent");
        helper.succeed();
        return true;
    }

    /** Une commande de la console, qui doit réussir. */
    private static void console(GameTestHelper helper, String line) {
        CommandSourceStack console = helper.getLevel().getServer().createCommandSourceStack().withSuppressedOutput();
        int result = helper.getLevel().getServer().getCommands().performPrefixedCommand(console, line);
        helper.assertTrue(result > 0, "commande refusée : " + line);
    }

    private static void grant(GameTestHelper helper, ServerPlayer player, String node, String value) {
        console(helper, "rank player " + select(player) + " set " + node + " " + value);
    }

    /** Le serveur d'essai ne connaît aucun pseudo : on vise le joueur connecté par un sélecteur. */
    private static String select(ServerPlayer player) {
        return "@a[name=" + player.getGameProfile().getName() + "]";
    }

    /** La commande (ou sous-commande) est-elle ouverte à ce joueur ? */
    private static boolean may(ServerPlayer player, String... path) {
        CommandSourceStack source = player.createCommandSourceStack();
        CommandNode<CommandSourceStack> node = player.server.getCommands().getDispatcher().getRoot();
        for (String name : path) {
            node = node.getChild(name);
            if (!node.canUse(source)) {
                return false;
            }
        }
        return true;
    }
}
