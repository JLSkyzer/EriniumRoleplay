package fr.eriniumgroup.roleplay.dev.gametest;

import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.command.util.FutureProgressListener;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.selector.CuboidRegionSelector;
import com.sk89q.worldedit.world.World;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import com.sk89q.worldguard.protection.managers.RegionManager;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import fr.eriniumgroup.roleplay.protection.ProtectionFeature;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeLocalPlayer;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeWorlds;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Timer;
import java.util.TimerTask;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Les commandes {@code /rg} passees dans le jeu. Le monde des GameTests est conserve d'un lancement a l'autre : chaque
 * essai retire d'abord ce qu'il va creer, et remet les flags globaux qu'il change.
 */
@GameTestHolder("erinium_roleplay")
@PrefixGameTestTemplate(false)
public final class RegionCommandGameTests {

    private static final String TEMPLATE = "vide";

    @GameTest(template = TEMPLATE)
    public static void defineCreatesRegionFromSelection(GameTestHelper helper) {
        FakePlayer admin = GameTestPlayers.admin(helper, "T5Definit");
        RegionManager regions = regions(helper);
        regions.removeRegion("t5_define");
        BlockVector3 min = at(helper, 0, 1, 0);
        BlockVector3 max = at(helper, 4, 4, 4);
        select(helper, admin, min, max);

        helper.assertTrue(GameTestPlayers.command(admin, "rg define t5_define") == 1, "define refuse");

        helper.succeedWhen(() -> {
            ProtectedRegion region = regions.getRegion("t5_define");
            helper.assertTrue(region != null, "region absente");
            helper.assertTrue(region.getMinimumPoint().equals(min) && region.getMaximumPoint().equals(max),
                    "bornes differentes de la selection : " + region.getMinimumPoint() + " " + region.getMaximumPoint());
            RegionManager nether = ProtectionFeature.regions(helper.getLevel().getServer().getLevel(Level.NETHER));
            helper.assertTrue(nether != null && nether.getRegion("t5_define") == null, "region vue dans le Nether");
        });
    }

    @GameTest(template = TEMPLATE)
    public static void unappliedFlagIsSaidSo(GameTestHelper helper) {
        GameTestPlayers.Recorder admin = GameTestPlayers.admin(helper, "T9Avis");
        RegionManager regions = regions(helper);
        regions.removeRegion("t9_avis");
        RegionFixture.define(helper, "t9_avis", new BlockPos(0, 1, 0), new BlockPos(4, 4, 4));
        GameTestPlayers.command(admin, "rg flag t9_avis entry deny");
        GameTestPlayers.command(admin, "rg flag t9_avis wind-charge-burst deny");
        GameTestPlayers.command(admin, "rg flag t9_avis pvp deny");

        helper.succeedWhen(() -> {
            String applied = admin.lastMessage("flag entry");
            String wind = admin.lastMessage("flag wind-charge-burst");
            String pvp = admin.lastMessage("flag pvp");
            helper.assertTrue(applied != null && wind != null && pvp != null, "reponses absentes");
            helper.assertTrue(!applied.contains("("), "avis en trop : " + applied);
            helper.assertTrue(wind.contains("(no effect in 1.20.1)"), "sans avis : " + wind);
            helper.assertTrue(!pvp.contains("("), "avis en trop : " + pvp);
            regions.removeRegion("t9_avis");
        });
    }

    /**
     * Les commandes qui portent sur tous les mondes. Sur un serveur dedie, la liste des mondes de WorldEdit plante
     * (d'ou WorldGuardPlatform.getWorlds) ; le serveur de GameTests ne le reproduit pas, il la recoit bien.
     */
    /* Lot à part, fini avec son travail : « rg load » recharge en tâche de fond et remplacerait le gestionnaire de
       régions qu'un autre essai est en train de relire. */
    @GameTest(template = TEMPLATE, batch = "regions_all_worlds", timeoutTicks = 4000)
    public static void allWorldsCommandsSucceed(GameTestHelper helper) {
        GameTestPlayers.Recorder admin = GameTestPlayers.admin(helper, "T11Mondes");
        for (String command : new String[] {"rg save", "rg load"}) {
            helper.assertTrue(GameTestPlayers.command(admin, command) == 1,
                    "/" + command + " refuse : " + admin.lastMessage(""));
        }
        helper.succeedWhen(() -> helper.assertTrue(
                com.sk89q.worldguard.WorldGuard.getInstance().getSupervisor().getTasks().isEmpty(), "rechargement en cours"));
    }

    /** WorldEdit date ses messages d'attente avec un Timer : non démon, il empêche le serveur dédié de s'éteindre. */
    @GameTest(template = TEMPLATE)
    public static void waitingMessagesDoNotHoldTheServer(GameTestHelper helper) throws ReflectiveOperationException {
        Field field = FutureProgressListener.class.getDeclaredField("timer");
        field.setAccessible(true);
        AtomicReference<Boolean> daemon = new AtomicReference<>();
        ((Timer) field.get(null)).schedule(new TimerTask() {
            @Override
            public void run() {
                daemon.set(Thread.currentThread().isDaemon());
            }
        }, 0);
        helper.succeedWhen(() -> {
            helper.assertTrue(daemon.get() != null, "tache pas encore passee");
            helper.assertTrue(daemon.get(), "thread des messages d'attente non demon");
        });
    }

    @GameTest(template = TEMPLATE)
    public static void priorityFlagAndOwnerAreApplied(GameTestHelper helper) {
        FakePlayer admin = GameTestPlayers.admin(helper, "T5Regle");
        // Ce que fait la connexion d'un joueur (un joueur fictif ne peut pas la jouer : Forge lui envoie des paquets).
        ProtectionFeature.rememberPlayer(admin.getGameProfile());
        RegionManager regions = regions(helper);
        regions.removeRegion("t5_regle");
        select(helper, admin, at(helper, 0, 1, 0), at(helper, 4, 4, 4));
        GameTestPlayers.command(admin, "rg define t5_regle");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(regions.getRegion("t5_regle") != null, "region absente"))
                .thenExecute(() -> {
                    helper.assertTrue(GameTestPlayers.command(admin, "rg setpriority t5_regle 10") == 1, "priorite");
                    helper.assertTrue(GameTestPlayers.command(admin, "rg flag t5_regle snow-melt deny") == 1, "flag");
                    helper.assertTrue(GameTestPlayers.command(admin, "rg addowner t5_regle T5Regle") == 1, "owner");
                })
                .thenWaitUntil(() -> {
                    ProtectedRegion region = regions.getRegion("t5_regle");
                    helper.assertTrue(region.getPriority() == 10, "priorite " + region.getPriority());
                    helper.assertTrue(region.getFlag(Flags.SNOW_MELT) == StateFlag.State.DENY, "flag non pose");
                    helper.assertTrue(region.getOwners().contains(admin.getUUID()), "owner absent");
                })
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE, batch = "regions_global")
    public static void globalFlagCanBeSet(GameTestHelper helper) {
        FakePlayer admin = GameTestPlayers.admin(helper, "T5Global");
        RegionManager regions = regions(helper);

        helper.assertTrue(GameTestPlayers.command(admin, "rg flag __global__ lighter deny") == 1, "flag global refuse");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(
                        globalFlag(regions, Flags.LIGHTER) == StateFlag.State.DENY, "flag global non pose"))
                .thenExecute(() -> GameTestPlayers.command(admin, "rg flag __global__ lighter"))
                .thenWaitUntil(() -> helper.assertTrue(globalFlag(regions, Flags.LIGHTER) == null, "flag non retire"))
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE, batch = "regions_global")
    public static void consoleTargetsAWorldByItsKey(GameTestHelper helper) {
        RegionManager nether = ProtectionFeature.regions(helper.getLevel().getServer().getLevel(Level.NETHER));
        String key = ForgeWorlds.key(helper.getLevel().getServer().getLevel(Level.NETHER));
        var console = helper.getLevel().getServer().createCommandSourceStack();
        var commands = helper.getLevel().getServer().getCommands();

        helper.assertTrue(commands.performPrefixedCommand(console,
                "rg flag -w " + key + " __global__ snow-melt deny") == 1, "commande console refusee");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(
                        globalFlag(nether, Flags.SNOW_MELT) == StateFlag.State.DENY, "flag non pose dans le Nether"))
                .thenExecute(() -> helper.assertTrue(
                        globalFlag(regions(helper), Flags.SNOW_MELT) == null, "flag pose dans l'overworld"))
                .thenExecute(() -> commands.performPrefixedCommand(console, "rg flag -w " + key + " __global__ snow-melt"))
                .thenWaitUntil(() -> helper.assertTrue(globalFlag(nether, Flags.SNOW_MELT) == null, "flag non retire"))
                .thenSucceed();
    }

    // Lot a part : "rg load" remplace toutes les regions en memoire par celles du disque.
    @GameTest(template = TEMPLATE, batch = "regions_reload", timeoutTicks = 200)
    public static void regionSurvivesSaveAndLoad(GameTestHelper helper) {
        FakePlayer admin = GameTestPlayers.admin(helper, "T5Sauve");
        RegionManager regions = regions(helper);
        regions.removeRegion("t5_sauve");
        select(helper, admin, at(helper, 0, 1, 0), at(helper, 4, 4, 4));
        GameTestPlayers.command(admin, "rg define t5_sauve");
        Path file = helper.getLevel().getServer().getWorldPath(LevelResource.ROOT)
                .resolve("erinium_roleplay/worldguard/worlds/" + ForgeWorlds.key(helper.getLevel()) + "/regions.yml");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(regions.getRegion("t5_sauve") != null, "region absente"))
                .thenExecute(() -> GameTestPlayers.command(admin, "rg save"))
                .thenWaitUntil(() -> helper.assertTrue(read(file).contains("t5_sauve"), "region non ecrite dans " + file))
                .thenExecute(() -> {
                    regions.removeRegion("t5_sauve");
                    GameTestPlayers.command(admin, "rg load");
                })
                .thenWaitUntil(() -> helper.assertTrue(
                        regions(helper).getRegion("t5_sauve") != null, "region non relue"))
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE)
    public static void playerWithoutPermissionIsRefused(GameTestHelper helper) {
        FakePlayer stranger = GameTestPlayers.stranger(helper, "T5Inconnu");
        RegionManager regions = regions(helper);
        regions.removeRegion("t5_refus");
        select(helper, stranger, at(helper, 0, 1, 0), at(helper, 4, 4, 4));

        helper.assertTrue(GameTestPlayers.command(stranger, "rg define t5_refus") == 0, "define accepte sans droit");

        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> helper.assertTrue(regions.getRegion("t5_refus") == null, "region creee sans droit"))
                .thenSucceed();
    }

    private static RegionManager regions(GameTestHelper helper) {
        RegionManager regions = ProtectionFeature.regions(helper.getLevel());
        helper.assertTrue(regions != null, "regions non chargees");
        return regions;
    }

    private static StateFlag.State globalFlag(RegionManager regions, StateFlag flag) {
        ProtectedRegion global = regions.getRegion(ProtectedRegion.GLOBAL_REGION);
        return global == null ? null : global.getFlag(flag);
    }

    private static BlockVector3 at(GameTestHelper helper, int x, int y, int z) {
        BlockPos pos = helper.absolutePos(new BlockPos(x, y, z));
        return BlockVector3.at(pos.getX(), pos.getY(), pos.getZ());
    }

    private static void select(GameTestHelper helper, FakePlayer player, BlockVector3 first, BlockVector3 second) {
        World world = ForgeWorlds.world(helper.getLevel());
        WorldEdit.getInstance().getSessionManager().get(ForgeLocalPlayer.of(player))
                .setRegionSelector(world, new CuboidRegionSelector(world, first, second));
    }

    private static String read(Path file) {
        try {
            return Files.isRegularFile(file) ? Files.readString(file, StandardCharsets.UTF_8) : "";
        } catch (IOException e) {
            return "";
        }
    }
}
