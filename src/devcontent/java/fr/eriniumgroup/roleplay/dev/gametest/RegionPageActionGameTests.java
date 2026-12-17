package fr.eriniumgroup.roleplay.dev.gametest;

import com.google.gson.JsonObject;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.selector.CuboidRegionSelector;
import com.sk89q.worldedit.world.World;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.RegionGroup;
import com.sk89q.worldguard.protection.flags.StateFlag;
import com.sk89q.worldguard.protection.managers.RegionManager;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import fr.eriniumgroup.roleplay.protection.ProtectionFeature;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeLocalPlayer;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeWorlds;
import fr.eriniumgroup.roleplay.protection.logic.PageRequest;
import fr.eriniumgroup.roleplay.protection.logic.PageRequest.Action;
import fr.eriniumgroup.roleplay.protection.page.RegionPageActions;
import fr.eriniumgroup.roleplay.protection.page.RegionPageState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.Map;

/** Ce que la page fait faire au serveur, et ce qu'il refuse. Tout se fait dans le tick de l'essai. */
@GameTestHolder("erinium_roleplay")
@PrefixGameTestTemplate(false)
public final class RegionPageActionGameTests {

    private static final String TEMPLATE = "vide";
    private static final String BATCH = "page_actions";
    private static final BlockPos MIN = new BlockPos(0, 1, 0);
    private static final BlockPos MAX = new BlockPos(2, 4, 4);
    private static final BlockPos INSIDE = new BlockPos(1, 2, 2);
    private static final String WORLD = "minecraft:overworld";

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void createAndRedefineFromSelection(GameTestHelper helper) {
        RegionManager regions = ProtectionFeature.regions(helper.getLevel());
        try (SimulatedPlayer staff = SimulatedPlayer.join(helper, "act_create", INSIDE, 2)) {
            refused(helper, staff, Action.CREATE, "act_new", Map.of(), "sans selection");
            select(helper, staff, MIN, MAX);
            refused(helper, staff, Action.CREATE, "nom interdit !", Map.of(), "nom");
            refused(helper, staff, Action.CREATE, "__global__", Map.of(), "global");
            refused(helper, staff, Action.CREATE, "act_new", Map.of("priorite", "abc"), "priorite");
            helper.assertTrue(!regions.hasRegion("act_new"), "region posee malgre le refus");

            RegionPageActions.Result made = apply(staff, Action.CREATE, "act_new", Map.of("priorite", "5"));
            helper.assertTrue(made.ok() && "act_new".equals(made.choisie()), "creation : " + made);
            ProtectedRegion created = regions.getRegion("act_new");
            helper.assertTrue(created.getPriority() == 5 && created.getMaximumPoint().equals(at(helper, MAX)),
                    "forme ou priorite");
            refused(helper, staff, Action.CREATE, "act_new", Map.of(), "doublon");

            apply(staff, Action.CREATE, "act_child", Map.of("parent", "act_new"));
            helper.assertTrue(regions.getRegion("act_child").getParent() == created, "parente a la creation");
            created.setFlag(Flags.PVP, StateFlag.State.DENY);
            created.getOwners().addPlayer(staff.getUUID());

            select(helper, staff, MIN, new BlockPos(2, 6, 2));
            expect(helper, staff, Action.REDEFINE, "act_new", Map.of());
            ProtectedRegion moved = regions.getRegion("act_new");
            helper.assertTrue(moved.getMaximumPoint().equals(at(helper, new BlockPos(2, 6, 2))), "forme non changee");
            helper.assertTrue(moved.getPriority() == 5 && moved.getFlag(Flags.PVP) == StateFlag.State.DENY
                    && moved.getOwners().contains(staff.getUUID()), "reglages perdus");
            helper.assertTrue(regions.getRegion("act_child").getParent() == moved, "l'enfant n'herite plus");
            refused(helper, staff, Action.REDEFINE, "__global__", Map.of(), "global redefini");

            expect(helper, staff, Action.DELETE, "act_new", Map.of());
            helper.assertTrue(!regions.hasRegion("act_new") && regions.getRegion("act_child").getParent() == null,
                    "suppression : l'enfant reste, sans parente");
            refused(helper, staff, Action.DELETE, "__global__", Map.of(), "global supprimee");
        } finally {
            regions.removeRegion("act_child");
            regions.removeRegion("act_new");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void priorityAndParent(GameTestHelper helper) throws Exception {
        try (RegionFixture one = RegionFixture.define(helper, "act_one", MIN, MAX);
             RegionFixture two = RegionFixture.define(helper, "act_two", MIN, MAX);
             SimulatedPlayer staff = SimulatedPlayer.join(helper, "act_prio", INSIDE, 2)) {
            expect(helper, staff, Action.PRIORITY, "act_one", Map.of("valeur", "7"));
            helper.assertTrue(one.region().getPriority() == 7, "priorite");
            expect(helper, staff, Action.PARENT, "act_one", Map.of("valeur", "act_two"));
            helper.assertTrue(one.region().getParent() == two.region(), "parente");
            refused(helper, staff, Action.PARENT, "act_two", Map.of("valeur", "act_one"), "boucle");
            refused(helper, staff, Action.PARENT, "act_one", Map.of("valeur", "inconnue"), "parente inconnue");
            expect(helper, staff, Action.PARENT, "act_one", Map.of("valeur", ""));
            helper.assertTrue(one.region().getParent() == null, "parente non retiree");
            refused(helper, staff, Action.PRIORITY, "act_one", Map.of("valeur", "abc"), "priorite texte");
            refused(helper, staff, Action.PRIORITY, "__global__", Map.of("valeur", "1"), "priorite de global");
            helper.assertTrue(one.region().getPriority() == 7, "priorite changee par un refus");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void addAndRemovePeople(GameTestHelper helper) {
        try (RegionFixture region = RegionFixture.define(helper, "act_people", MIN, MAX);
             SimulatedPlayer staff = SimulatedPlayer.join(helper, "act_boss", INSIDE, 2);
             SimulatedPlayer friend = SimulatedPlayer.join(helper, "act_friend", INSIDE)) {
            expect(helper, staff, Action.ADD_PERSON, "act_people", Map.of("role", "members", "nom", "act_friend"));
            helper.assertTrue(region.region().getMembers().contains(friend.getUUID()), "membre absent");
            refused(helper, staff, Action.ADD_PERSON, "act_people",
                    Map.of("role", "members", "nom", "act_friend"), "deja membre");
            refused(helper, staff, Action.ADD_PERSON, "act_people",
                    Map.of("role", "members", "nom", "PersonneInconnue_x"), "inconnu");
            refused(helper, staff, Action.ADD_PERSON, "act_people", Map.of("role", "chefs", "nom", "act_friend"),
                    "role");
            expect(helper, staff, Action.ADD_PERSON, "act_people", Map.of("role", "owners", "nom", "act_friend"));
            expect(helper, staff, Action.REMOVE_PERSON, "act_people",
                    Map.of("role", "members", "id", friend.getUUID().toString()));
            helper.assertTrue(!region.region().getMembers().contains(friend.getUUID())
                    && region.region().getOwners().contains(friend.getUUID()), "retrait");
            region.region().getMembers().addPlayer("Ancien");
            expect(helper, staff, Action.REMOVE_PERSON, "act_people", Map.of("role", "members", "id", "name:ancien"));
            helper.assertTrue(region.region().getMembers().size() == 0, "pseudo non retire");
            refused(helper, staff, Action.REMOVE_PERSON, "act_people", Map.of("role", "members", "id", "xyz"),
                    "identifiant");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void flagsAreParsedLikeTheCommand(GameTestHelper helper) {
        try (RegionFixture region = RegionFixture.define(helper, "act_flags", MIN, MAX);
             SimulatedPlayer staff = SimulatedPlayer.join(helper, "act_flagger", INSIDE, 2)) {
            ProtectedRegion r = region.region();
            expect(helper, staff, Action.FLAG, "act_flags", Map.of("flag", "pvp", "valeur", "deny", "groupe", "members"));
            helper.assertTrue(r.getFlag(Flags.PVP) == StateFlag.State.DENY
                    && r.getFlag(Flags.PVP.getRegionGroupFlag()) == RegionGroup.MEMBERS, "pvp pour les membres");
            expect(helper, staff, Action.FLAG, "act_flags", Map.of("flag", "pvp", "valeur", "deny", "groupe", "all"));
            helper.assertTrue(r.getFlag(Flags.PVP.getRegionGroupFlag()) == null, "groupe par defaut garde");
            expect(helper, staff, Action.FLAG, "act_flags", Map.of("flag", "pvp"));
            helper.assertTrue(r.getFlag(Flags.PVP) == null && r.getFlag(Flags.PVP.getRegionGroupFlag()) == null,
                    "pvp non retire");
            expect(helper, staff, Action.FLAG, "act_flags", Map.of("flag", "heal-amount", "valeur", "3"));
            helper.assertTrue(r.getFlag(Flags.HEAL_AMOUNT) == 3, "nombre");
            expect(helper, staff, Action.FLAG, "act_flags", Map.of("flag", "teleport", "valeur", "here"));
            helper.assertTrue(r.getFlag(Flags.TELE_LOC) != null, "lieu");

            refused(helper, staff, Action.FLAG, "act_flags", Map.of("flag", "inconnu", "valeur", "x"), "flag inconnu");
            refused(helper, staff, Action.FLAG, "act_flags",
                    Map.of("flag", "wind-charge-burst", "valeur", "deny"), "flag sans effet");
            refused(helper, staff, Action.FLAG, "act_flags", Map.of("flag", "pvp", "valeur", "peut-être"), "valeur");
            refused(helper, staff, Action.FLAG, "act_flags",
                    Map.of("flag", "pvp", "valeur", "deny", "groupe", "tout-le-monde"), "groupe");
            refused(helper, staff, Action.FLAG, "act_flags", Map.of("flag", "heal-amount", "valeur", "beaucoup"),
                    "nombre illisible");
            helper.assertTrue(r.getFlag(Flags.PVP) == null && r.getFlag(Flags.HEAL_AMOUNT) == 3, "region changee");
        }
        helper.succeed();
    }

    /** La page ne renvoie pas la valeur quand seul « pour qui » change : relue puis réécrite, elle changerait. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void changingOnlyTheGroupKeepsTheValue(GameTestHelper helper) {
        try (RegionFixture region = RegionFixture.define(helper, "act_group", MIN, MAX);
             SimulatedPlayer staff = SimulatedPlayer.join(helper, "act_grouper", INSIDE, 2)) {
            ProtectedRegion r = region.region();
            expect(helper, staff, Action.FLAG, "act_group", Map.of("flag", "pvp", "valeur", "deny"));
            expect(helper, staff, Action.FLAG, "act_group", Map.of("flag", "pvp", "groupe", "members"));
            helper.assertTrue(r.getFlag(Flags.PVP) == StateFlag.State.DENY
                    && r.getFlag(Flags.PVP.getRegionGroupFlag()) == RegionGroup.MEMBERS, "pvp pour les membres");
            expect(helper, staff, Action.FLAG, "act_group", Map.of("flag", "pvp", "groupe", "all"));
            helper.assertTrue(r.getFlag(Flags.PVP) == StateFlag.State.DENY
                    && r.getFlag(Flags.PVP.getRegionGroupFlag()) == null, "pvp pour tout le monde");

            expect(helper, staff, Action.FLAG, "act_group", Map.of("flag", "teleport", "valeur", "here"));
            var lieu = r.getFlag(Flags.TELE_LOC);
            expect(helper, staff, Action.FLAG, "act_group", Map.of("flag", "teleport", "groupe", "all"));
            helper.assertTrue(lieu.equals(r.getFlag(Flags.TELE_LOC)), "lieu change par le seul groupe");

            refused(helper, staff, Action.FLAG, "act_group", Map.of("flag", "build", "groupe", "members"),
                    "groupe d'un reglage absent");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void ownerChoosesWhoMayUseHisRegion(GameTestHelper helper) {
        try (RegionFixture region = RegionFixture.define(helper, "act_home", MIN, MAX);
             SimulatedPlayer owner = SimulatedPlayer.join(helper, "act_owner", INSIDE);
             SimulatedPlayer friend = SimulatedPlayer.join(helper, "act_guest", INSIDE)) {
            ProtectedRegion r = region.region();
            r.getOwners().addPlayer(owner.getUUID());
            expect(helper, owner, Action.OWNER_ACCESS, "act_home", Map.of("flag", "chest-access", "choix", "members"));
            helper.assertTrue(r.getFlag(Flags.CHEST_ACCESS) == StateFlag.State.DENY
                    && r.getFlag(Flags.CHEST_ACCESS.getRegionGroupFlag()) == RegionGroup.NON_MEMBERS, "membres");
            expect(helper, owner, Action.OWNER_ACCESS, "act_home", Map.of("flag", "chest-access", "choix", "everyone"));
            helper.assertTrue(r.getFlag(Flags.CHEST_ACCESS) == StateFlag.State.ALLOW
                    && r.getFlag(Flags.CHEST_ACCESS.getRegionGroupFlag()) == null, "tous");
            for (String choice : new String[] {"members", "everyone"}) {
                expect(helper, owner, Action.OWNER_ACCESS, "act_home", Map.of("flag", "entry", "choix", choice));
                JsonObject entry = RegionPageState.build(owner, null, "act_home", false).getAsJsonObject("choisie")
                        .getAsJsonObject("acces").getAsJsonObject("entry");
                helper.assertTrue(choice.equals(entry.get("choix").getAsString())
                        && !entry.get("verrou").getAsBoolean(), "entree " + choice + " : " + entry);
            }
            expect(helper, owner, Action.ADD_PERSON, "act_home", Map.of("role", "members", "nom", "act_guest"));
            helper.assertTrue(r.getMembers().contains(friend.getUUID()), "membre");
            refused(helper, owner, Action.OWNER_ACCESS, "act_home", Map.of("flag", "pvp", "choix", "members"),
                    "flag hors liste");
            refused(helper, owner, Action.OWNER_ACCESS, "act_home", Map.of("flag", "use", "choix", "personne"),
                    "choix inconnu");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void ownerCannotReachBeyondHisRights(GameTestHelper helper) {
        RegionManager regions = ProtectionFeature.regions(helper.getLevel());
        try (RegionFixture mine = RegionFixture.define(helper, "act_mine", MIN, MAX);
             RegionFixture other = RegionFixture.define(helper, "act_theirs", MIN, MAX);
             SimulatedPlayer owner = SimulatedPlayer.join(helper, "act_small", INSIDE);
             SimulatedPlayer friend = SimulatedPlayer.join(helper, "act_pal", INSIDE)) {
            mine.region().getOwners().addPlayer(owner.getUUID());
            refused(helper, owner, Action.FLAG, "act_theirs", Map.of("flag", "greeting", "valeur", "x"), "etrangere");
            refused(helper, owner, Action.ADD_PERSON, "act_theirs",
                    Map.of("role", "members", "nom", "act_pal"), "etrangere");
            refused(helper, owner, Action.OWNER_ACCESS, "act_theirs",
                    Map.of("flag", "use", "choix", "everyone"), "etrangere");
            helper.assertTrue(other.region().getFlags().isEmpty() && other.region().getMembers().size() == 0,
                    "region etrangere modifiee");

            select(helper, owner, MIN, MAX);
            refused(helper, owner, Action.CREATE, "act_stolen", Map.of(), "creation");
            refused(helper, owner, Action.REDEFINE, "act_mine", Map.of(), "forme");
            refused(helper, owner, Action.DELETE, "act_mine", Map.of(), "suppression");
            refused(helper, owner, Action.PRIORITY, "act_mine", Map.of("valeur", "99"), "priorite");
            refused(helper, owner, Action.PARENT, "act_mine", Map.of("valeur", "act_theirs"), "parente");
            refused(helper, owner, Action.FLAG, "act_mine", Map.of("flag", "pvp", "valeur", "deny"), "flag du staff");
            refused(helper, owner, Action.ADD_PERSON, "act_mine",
                    Map.of("role", "owners", "nom", "act_pal"), "proprietaire ajoute");
            refused(helper, owner, Action.TELEPORT, "act_mine", Map.of(), "teleportation");
            helper.assertTrue(!regions.hasRegion("act_stolen") && regions.getRegion("act_mine") == mine.region()
                    && mine.region().getPriority() == 0 && mine.region().getParent() == null
                    && mine.region().getFlags().isEmpty() && mine.region().getOwners().size() == 1,
                    "region modifiee");

            mine.region().setFlag(Flags.CHEST_ACCESS, StateFlag.State.DENY);
            mine.region().setFlag(Flags.CHEST_ACCESS.getRegionGroupFlag(), RegionGroup.ALL);
            refused(helper, owner, Action.OWNER_ACCESS, "act_mine",
                    Map.of("flag", "chest-access", "choix", "everyone"), "scelle leve");
            helper.assertTrue(mine.region().getFlag(Flags.CHEST_ACCESS) == StateFlag.State.DENY, "scelle modifie");
        } finally {
            regions.removeRegion("act_stolen");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void ownerMessageIsCleaned(GameTestHelper helper) {
        try (RegionFixture region = RegionFixture.define(helper, "act_hello", MIN, MAX);
             SimulatedPlayer owner = SimulatedPlayer.join(helper, "act_host", INSIDE)) {
            region.region().getOwners().addPlayer(owner.getUUID());
            expect(helper, owner, Action.FLAG, "act_hello", Map.of("flag", "greeting", "valeur", "&cSalut\\nà tous"));
            helper.assertTrue("Salut à tous".equals(region.region().getFlag(Flags.GREET_MESSAGE)),
                    "message : " + region.region().getFlag(Flags.GREET_MESSAGE));
            expect(helper, owner, Action.FLAG, "act_hello", Map.of("flag", "greeting", "valeur", "  "));
            helper.assertTrue(region.region().getFlag(Flags.GREET_MESSAGE) == null, "message non retire");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void staffTeleportsToAFreeSpot(GameTestHelper helper) {
        helper.setBlock(new BlockPos(1, 1, 1), Blocks.STONE);
        try (RegionFixture room = RegionFixture.define(helper, "act_room", MIN, new BlockPos(2, 4, 2));
             RegionFixture sky = RegionFixture.define(helper, "act_sky", new BlockPos(0, 40, 0),
                     new BlockPos(2, 44, 2));
             SimulatedPlayer staff = SimulatedPlayer.join(helper, "act_tp", new BlockPos(5, 2, 5), 2)) {
            expect(helper, staff, Action.TELEPORT, "act_room", Map.of());
            BlockPos feet = helper.absolutePos(new BlockPos(1, 2, 1));
            helper.assertTrue(staff.blockPosition().equals(feet), "arrivee " + staff.blockPosition() + " / " + feet);
            refused(helper, staff, Action.TELEPORT, "act_sky", Map.of(), "aucune place libre");
            refused(helper, staff, Action.TELEPORT, "__global__", Map.of(), "global");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void missingRegionsAndWorldsAreReported(GameTestHelper helper) {
        try (RegionFixture region = RegionFixture.define(helper, "act_here", MIN, MAX);
             SimulatedPlayer staff = SimulatedPlayer.join(helper, "act_lost", INSIDE, 2)) {
            RegionPageActions.Result gone = apply(staff, Action.DELETE, "nexiste_pas", Map.of());
            helper.assertTrue(!gone.ok() && "cadastre.msg.region_gone".equals(key(gone)), "disparue : " + gone);
            RegionPageActions.Result elsewhere = RegionPageActions.apply(staff,
                    new PageRequest(Action.DELETE, "minecraft:nulle_part", "act_here", Map.of()));
            helper.assertTrue(!elsewhere.ok() && ProtectionFeature.regions(helper.getLevel()).hasRegion("act_here"),
                    "monde inconnu : " + elsewhere);
            refused(helper, staff, Action.OPEN, "", Map.of(), "demande de suivi");
        }
        helper.succeed();
    }

    private static RegionPageActions.Result apply(ServerPlayer player, Action action, String region,
                                                  Map<String, String> args) {
        return RegionPageActions.apply(player, new PageRequest(action, WORLD, region, args));
    }

    private static void expect(GameTestHelper helper, ServerPlayer player, Action action, String region,
                               Map<String, String> args) {
        RegionPageActions.Result result = apply(player, action, region, args);
        helper.assertTrue(result.ok() && key(result).startsWith("cadastre.msg."),
                action + " " + region + " " + args + " refuse : " + result.message());
    }

    private static void refused(GameTestHelper helper, ServerPlayer player, Action action, String region,
                                Map<String, String> args, String why) {
        RegionPageActions.Result result = apply(player, action, region, args);
        helper.assertTrue(!result.ok() && !result.message().getString().isBlank(), why + " accepte : " + result);
    }

    /** La clé de traduction de la réponse ; vide si c'est une phrase (message d'un lecteur de valeur de WorldGuard). */
    private static String key(RegionPageActions.Result result) {
        return result.message().getContents() instanceof TranslatableContents contents ? contents.getKey() : "";
    }

    private static BlockVector3 at(GameTestHelper helper, BlockPos relative) {
        BlockPos pos = helper.absolutePos(relative);
        return BlockVector3.at(pos.getX(), pos.getY(), pos.getZ());
    }

    private static void select(GameTestHelper helper, ServerPlayer player, BlockPos first, BlockPos second) {
        World world = ForgeWorlds.world(helper.getLevel());
        WorldEdit.getInstance().getSessionManager().get(ForgeLocalPlayer.of(player)).setRegionSelector(world,
                new CuboidRegionSelector(world, at(helper, first), at(helper, second)));
    }
}
