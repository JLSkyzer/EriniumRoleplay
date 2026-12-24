package fr.eriniumgroup.roleplay.dev.gametest;

import fr.eriniumgroup.roleplay.core.Reference;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeWorlds;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** Les réponses de {@code /rg} : des clés chez le joueur, de l'anglais dans la console. */
@GameTestHolder(Reference.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RegionTextGameTests {

    private static final String TEMPLATE = "vide";
    private static final String BATCH = "regions_text";
    private static final BlockPos MIN = new BlockPos(0, 1, 0);
    private static final BlockPos MAX = new BlockPos(2, 4, 4);
    private static final BlockPos INSIDE = new BlockPos(1, 2, 2);

    private RegionTextGameTests() {
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void answersAndErrorsReachThePlayerAsKeys(GameTestHelper helper) {
        RegionFixture region = RegionFixture.define(helper, "text_rg", MIN, MAX);
        SimulatedPlayer admin = SimulatedPlayer.join(helper, "text_admin", INSIDE, 2);
        run(helper, admin.createCommandSourceStack(), "rg define");
        run(helper, admin.createCommandSourceStack(), "rg info text_absente");
        run(helper, admin.createCommandSourceStack(), "rg setpriority text_rg 3");
        helper.runAfterDelay(10, () -> {
            try (region; admin) {
                helper.assertTrue(Heard.keys(admin, "rg.too_few"), "arguments manquants : pas de clé");
                helper.assertTrue(Heard.keys(admin, "rg.region_missing", "text_absente"), "région absente : pas de clé");
                helper.assertTrue(Heard.keys(admin, "rg.priority_set", "text_rg", "3"), "priorité : pas de clé");
                helper.succeed();
            }
        });
    }

    /**
     * L'erreur d'une tâche passe par le convertisseur d'exceptions, pas par le pont des commandes. La tâche tourne en
     * temps réel alors que ce serveur enchaîne les ticks sans attendre : on laisse beaucoup de ticks.
     */
    @GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 4000)
    public static void anErrorFoundInTheBackgroundIsAKeyToo(GameTestHelper helper) {
        RegionFixture parent = RegionFixture.define(helper, "text_parent", MIN, MAX);
        RegionFixture child = RegionFixture.define(helper, "text_child", MIN, MAX);
        SimulatedPlayer admin = SimulatedPlayer.join(helper, "text_remover", INSIDE, 2);
        run(helper, admin.createCommandSourceStack(), "rg setparent text_child text_parent");
        run(helper, admin.createCommandSourceStack(), "rg remove text_parent");
        helper.succeedWhen(() -> {
            helper.assertTrue(Heard.keys(admin, "rg.has_children", "text_parent"),
                    "région avec enfants : pas de clé, reçu " + Heard.all(admin));
            admin.close();
            child.close();
            parent.close();
        });
    }

    /** La fiche, la liste et une faute de saisie : rien n'arrive en phrase toute faite. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void theSheetTheListAndAMistakeAreKeys(GameTestHelper helper) {
        RegionFixture region = RegionFixture.define(helper, "text_sheet", MIN, MAX);
        SimulatedPlayer admin = SimulatedPlayer.join(helper, "text_reader", INSIDE, 2);
        run(helper, admin.createCommandSourceStack(), "rg info text_sheet");
        run(helper, admin.createCommandSourceStack(), "rg list -i text_sheet");
        run(helper, admin.createCommandSourceStack(), "rg flags text_sheet");
        run(helper, admin.createCommandSourceStack(), "rg remove text_sheet -f -u");
        helper.runAfterDelay(20, () -> {
            try (region; admin) {
                helper.assertTrue(Heard.keys(admin, "rg.info.title", "rg.info.region", "rg.info.flags", "rg.info.owners",
                        "rg.info.members", "rg.info.bounds"), "fiche : clés manquantes");
                helper.assertTrue(Heard.keys(admin, "rg.list.title", "rg.button.info"), "liste : clés manquantes");
                helper.assertTrue(Heard.keys(admin, "rg.flags.title", "rg.value.allow", "rg.value.deny"),
                        "aide aux flags : clés manquantes");
                helper.assertTrue(Heard.keys(admin, "rg.remove_both"), "faute de saisie : pas de clé");
                helper.succeed();
            }
        });
    }

    /** Les refus du reste de WorldGuard : valeurs de flags, nombre illisible, monde inconnu, bulle d'un membre. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void badValuesAndTooltipsAreKeys(GameTestHelper helper) {
        RegionFixture region = RegionFixture.define(helper, "text_values", MIN, MAX);
        SimulatedPlayer admin = SimulatedPlayer.join(helper, "text_values_op", INSIDE, 2);
        region.region().getMembers().addPlayer(admin.getUUID());
        region.region().getMembers().addGroup("text_group");
        run(helper, admin.createCommandSourceStack(), "rg flag text_values pvp peutetre");
        run(helper, admin.createCommandSourceStack(), "rg flag text_values teleport nimporte");
        run(helper, admin.createCommandSourceStack(), "rg setpriority text_values abc");
        run(helper, admin.createCommandSourceStack(), "rg info -w nulle_part text_values");
        run(helper, admin.createCommandSourceStack(), "rg info text_values");
        helper.runAfterDelay(20, () -> {
            try (region; admin) {
                String all = " reçu " + Heard.all(admin);
                helper.assertTrue(Heard.keys(admin, "wg.flag.state", "peutetre"), "état illisible :" + all);
                helper.assertTrue(Heard.keys(admin, "wg.flag.location"), "lieu illisible :" + all);
                helper.assertTrue(Heard.keys(admin, "wg.number_expected_value", "abc"), "nombre illisible :" + all);
                helper.assertTrue(Heard.keys(admin, "wg.match.world"), "monde inconnu :" + all);
                helper.assertTrue(Heard.keys(admin, "wg.domain.groups", "wg.domain.copy"), "bulles :" + all);
                var root = helper.getLevel().getServer().getCommands().getDispatcher().getRoot();
                helper.assertTrue(root.getChild("wg") == null && root.getChild("worldguard") == null,
                        "/wg est branchée : la traduire et la retirer de la liste blanche de RawTextTest");
                helper.succeed();
            }
        });
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void theConsoleReadsEnglish(GameTestHelper helper) {
        List<String> read = new ArrayList<>();
        CommandSource listener = new CommandSource() {
            @Override
            public void sendSystemMessage(Component message) {
                read.add(message.getString());
            }

            @Override
            public boolean acceptsSuccess() {
                return true;
            }

            @Override
            public boolean acceptsFailure() {
                return true;
            }

            @Override
            public boolean shouldInformAdmins() {
                return false;
            }
        };
        CommandSourceStack console = helper.getLevel().getServer().createCommandSourceStack().withSource(listener);
        run(helper, console, "rg info -w " + ForgeWorlds.key(helper.getLevel()) + " text_absente");
        helper.succeedWhen(() -> helper.assertTrue(
                read.contains("No region could be found with the name of 'text_absente'."), "console : " + read));
    }

    private static void run(GameTestHelper helper, CommandSourceStack source, String command) {
        helper.getLevel().getServer().getCommands().performPrefixedCommand(source, command);
    }
}
