package fr.eriniumgroup.roleplay.dev.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.RegionGroup;
import com.sk89q.worldguard.protection.flags.StateFlag;
import com.sk89q.worldguard.protection.managers.RegionManager;
import com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion;
import fr.eriniumgroup.roleplay.protection.ProtectionFeature;
import fr.eriniumgroup.roleplay.protection.page.RegionPageState;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Ce que le serveur envoie à la page des régions. Tout se fait dans le tick de l'essai, les régions posées étant
 * retirées avant de rendre la main : les essais voisins ne les voient jamais.
 */
@GameTestHolder("erinium_roleplay")
@PrefixGameTestTemplate(false)
public final class RegionPageStateGameTests {

    private static final String TEMPLATE = "vide";
    private static final String BATCH = "page";
    private static final BlockPos MIN = new BlockPos(0, 1, 0);
    private static final BlockPos MAX = new BlockPos(2, 4, 4);
    private static final BlockPos INSIDE = new BlockPos(1, 2, 2);

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void staffSeesEveryRegionAndGlobalFirst(GameTestHelper helper) {
        try (RegionFixture first = RegionFixture.define(helper, "page_staff_a", MIN, MAX);
             RegionFixture second = RegionFixture.define(helper, "page_staff_b", MIN, MAX);
             SimulatedPlayer staff = SimulatedPlayer.join(helper, "page_staff", INSIDE, 2)) {
            first.region().getOwners().addPlayer("Ancien");
            first.region().setFlag(Flags.PVP, StateFlag.State.DENY);
            JsonObject state = RegionPageState.build(staff, null, "page_staff_a", true);
            List<String> ids = ids(state);
            helper.assertTrue("staff".equals(state.get("role").getAsString()), "role " + state.get("role"));
            helper.assertTrue("__global__".equals(ids.get(0)), "__global__ pas en tete : " + ids);
            helper.assertTrue(ids.contains("page_staff_a") && ids.contains("page_staff_b"), "regions absentes " + ids);
            JsonObject a = region(state, "page_staff_a");
            helper.assertTrue(a.get("ici").getAsBoolean() && a.get("distance").getAsInt() == 0, "ici : " + a);
            helper.assertTrue(a.get("regles").getAsInt() == 1, "regles : " + a);
            JsonArray corners = a.getAsJsonArray("points");
            helper.assertTrue(corners.size() == 4 && span(corners, 0) == 3 && span(corners, 1) == 5,
                    "coins du pave : " + corners);
            helper.assertTrue("name:ancien".equals(a.getAsJsonArray("proprios").get(0).getAsJsonObject()
                    .get("id").getAsString()), "proprios : " + a);
            JsonObject rules = state.getAsJsonObject("choisie").getAsJsonObject("regles");
            helper.assertTrue("deny".equals(rules.getAsJsonObject("pvp").get("v").getAsString()), "pvp : " + rules);
            helper.assertTrue(!state.getAsJsonObject("choisie").has("acces"), "acces envoye au staff");
            helper.assertTrue(state.getAsJsonArray("flags").size() > 90, "catalogue absent");
            helper.assertTrue(!RegionPageState.build(staff, null, null, false).has("flags"), "catalogue en trop");
        }
        helper.succeed();
    }

    private static int span(JsonArray points, int axis) {
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        for (JsonElement point : points) {
            int value = point.getAsJsonArray().get(axis).getAsInt();
            min = Math.min(min, value);
            max = Math.max(max, value);
        }
        return max - min;
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void ownerSeesOwnAndChildRegionsOnly(GameTestHelper helper) throws Exception {
        try (RegionFixture child = RegionFixture.define(helper, "page_child", MIN, MAX);
             RegionFixture parent = RegionFixture.define(helper, "page_parent", MIN, MAX);
             RegionFixture foreign = RegionFixture.define(helper, "page_foreign", MIN, MAX);
             RegionFixture member = RegionFixture.define(helper, "page_member", MIN, MAX);
             SimulatedPlayer owner = SimulatedPlayer.join(helper, "page_owner", INSIDE)) {
            parent.region().getOwners().addPlayer(owner.getUUID());
            child.region().setParent(parent.region());
            member.region().getMembers().addPlayer(owner.getUUID());
            JsonObject state = RegionPageState.build(owner, null, null, false);
            helper.assertTrue("owner".equals(state.get("role").getAsString()), "role " + state.get("role"));
            List<String> ids = ids(state);
            helper.assertTrue(ids.size() == 2 && ids.contains("page_child") && ids.contains("page_parent"),
                    "proprietaire : " + ids);
            JsonObject parentJson = region(state, "page_parent");
            helper.assertTrue("page_owner".equals(parentJson.getAsJsonArray("proprios").get(0).getAsJsonObject()
                    .get("nom").getAsString()), "nom du proprietaire : " + parentJson);
            helper.assertTrue("page_parent".equals(region(state, "page_child").get("parent").getAsString()),
                    "parente absente");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void strangerSeesNothing(GameTestHelper helper) {
        try (RegionFixture region = RegionFixture.define(helper, "page_private", MIN, MAX);
             SimulatedPlayer stranger = SimulatedPlayer.join(helper, "page_stranger", INSIDE)) {
            JsonObject state = RegionPageState.build(stranger, null, null, false);
            helper.assertTrue(ids(state).isEmpty(), "etranger : " + ids(state));
            helper.assertTrue(state.get("choisie").isJsonNull(), "choisie : " + state.get("choisie"));
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void ownerCannotSelectForeignRegion(GameTestHelper helper) {
        try (RegionFixture mine = RegionFixture.define(helper, "page_mine", MIN, MAX);
             RegionFixture other = RegionFixture.define(helper, "page_other", MIN, MAX);
             SimulatedPlayer owner = SimulatedPlayer.join(helper, "page_select", INSIDE)) {
            mine.region().getOwners().addPlayer(owner.getUUID());
            for (String forged : new String[] {"page_other", "__global__", "inconnue"}) {
                JsonObject state = RegionPageState.build(owner, null, forged, false);
                helper.assertTrue(state.get("choisie").isJsonNull(), forged + " lue : " + state.get("choisie"));
            }
            // Témoin : sa propre région, elle, se choisit.
            JsonObject state = RegionPageState.build(owner, null, "page_mine", false);
            helper.assertTrue("page_mine".equals(state.getAsJsonObject("choisie").get("id").getAsString()),
                    "sa region refusee");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void sealedChestIsLockedForOwner(GameTestHelper helper) {
        try (RegionFixture sealed = RegionFixture.define(helper, "page_sealed", MIN, MAX);
             SimulatedPlayer owner = SimulatedPlayer.join(helper, "page_seal", INSIDE)) {
            sealed.region().getOwners().addPlayer(owner.getUUID());
            sealed.region().setFlag(Flags.CHEST_ACCESS, StateFlag.State.DENY);
            sealed.region().setFlag(Flags.CHEST_ACCESS.getRegionGroupFlag(), RegionGroup.ALL);
            sealed.region().setFlag(Flags.PVP, StateFlag.State.DENY);
            sealed.region().setFlag(Flags.GREET_MESSAGE, "Salut");
            JsonObject chosen = RegionPageState.build(owner, null, "page_sealed", false).getAsJsonObject("choisie");
            helper.assertTrue(access(chosen, "chest-access").get("verrou").getAsBoolean(), "scelle : " + chosen);
            helper.assertTrue(!access(chosen, "use").get("verrou").getAsBoolean(), "use verrouille : " + chosen);
            JsonObject rules = chosen.getAsJsonObject("regles");
            helper.assertTrue(rules.keySet().equals(java.util.Set.of("greeting")), "regles lisibles : " + rules);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void parentDenyLocksOwnerAccess(GameTestHelper helper) throws Exception {
        try (RegionFixture child = RegionFixture.define(helper, "page_flat", MIN, MAX);
             RegionFixture parent = RegionFixture.define(helper, "page_building", MIN, MAX);
             SimulatedPlayer owner = SimulatedPlayer.join(helper, "page_tenant", INSIDE);
             SimulatedPlayer staff = SimulatedPlayer.join(helper, "page_boss", INSIDE, 2)) {
            child.region().setParent(parent.region());
            child.region().getOwners().addPlayer(owner.getUUID());
            parent.region().setFlag(Flags.USE, StateFlag.State.DENY);
            JsonObject chosen = RegionPageState.build(owner, null, "page_flat", false).getAsJsonObject("choisie");
            JsonObject use = access(chosen, "use");
            helper.assertTrue(use.get("verrou").getAsBoolean() && "members".equals(use.get("choix").getAsString()),
                    "heritage : " + use);
            JsonObject rule = RegionPageState.build(staff, null, "page_flat", false).getAsJsonObject("choisie")
                    .getAsJsonObject("regles").getAsJsonObject("use");
            helper.assertTrue(!rule.has("v") && "page_building".equals(rule.getAsJsonObject("herite").get("de")
                    .getAsString()), "valeur heritee : " + rule);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void unsetAccessShowsRealAnswer(GameTestHelper helper) {
        try (RegionFixture plain = RegionFixture.define(helper, "page_plain", MIN, MAX);
             SimulatedPlayer owner = SimulatedPlayer.join(helper, "page_unset", INSIDE)) {
            plain.region().getOwners().addPlayer(owner.getUUID());
            JsonObject chosen = RegionPageState.build(owner, null, "page_plain", false).getAsJsonObject("choisie");
            helper.assertTrue("everyone".equals(access(chosen, "entry").get("choix").getAsString()), "entry " + chosen);
            helper.assertTrue("members".equals(access(chosen, "use").get("choix").getAsString()), "use " + chosen);
            helper.assertTrue("members".equals(access(chosen, "chest-access").get("choix").getAsString()),
                    "coffres " + chosen);
            for (String flag : new String[] {"entry", "use", "chest-access"}) {
                helper.assertTrue(!access(chosen, flag).get("verrou").getAsBoolean(), flag + " verrouille");
            }
        }
        helper.succeed();
    }

    /** Seul dans son lot : mille régions de trop feraient tronquer les listes des essais voisins. */
    @GameTest(template = TEMPLATE, batch = "page_huge")
    public static void hugeWorldIsTruncatedAndCounted(GameTestHelper helper) {
        RegionManager regions = ProtectionFeature.regions(helper.getLevel());
        List<String> added = new ArrayList<>();
        try (SimulatedPlayer owner = SimulatedPlayer.join(helper, "page_mogul", INSIDE)) {
            for (int i = 0; i < 1005; i++) {
                ProtectedCuboidRegion region = new ProtectedCuboidRegion("page_huge_" + i,
                        BlockVector3.at(100_000 + i * 4, 0, 0), BlockVector3.at(100_002 + i * 4, 2, 2));
                region.getOwners().addPlayer(owner.getUUID());
                regions.addRegion(region);
                added.add(region.getId());
            }
            JsonObject state = RegionPageState.build(owner, null, "page_huge_1004", false);
            List<String> ids = ids(state);
            helper.assertTrue(ids.size() == 1000, "envoyees : " + ids.size());
            helper.assertTrue(state.get("manquantes").getAsInt() == 5, "manquantes : " + state.get("manquantes"));
            // La plus lointaine est la choisie : elle reste, et les plus proches d'abord.
            helper.assertTrue(ids.contains("page_huge_1004") && ids.contains("page_huge_0")
                    && !ids.contains("page_huge_1003"), "tri par distance");
            int size = state.toString().getBytes(StandardCharsets.UTF_8).length;
            helper.assertTrue(size < 900_000, "taille : " + size);
        } finally {
            added.forEach(regions::removeRegion);
        }
        helper.succeed();
    }

    private static List<String> ids(JsonObject state) {
        List<String> ids = new ArrayList<>();
        for (JsonElement region : state.getAsJsonArray("regions")) {
            ids.add(region.getAsJsonObject().get("id").getAsString());
        }
        return ids;
    }

    private static JsonObject region(JsonObject state, String id) {
        for (JsonElement region : state.getAsJsonArray("regions")) {
            if (id.equals(region.getAsJsonObject().get("id").getAsString())) {
                return region.getAsJsonObject();
            }
        }
        throw new IllegalStateException("region absente : " + id);
    }

    private static JsonObject access(JsonObject chosen, String flag) {
        return chosen.getAsJsonObject("acces").getAsJsonObject(flag);
    }
}
