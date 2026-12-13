package fr.eriniumgroup.roleplay.dev.gametest;

import com.sk89q.worldedit.util.Location;
import com.sk89q.worldedit.world.gamemode.GameModes;
import com.sk89q.worldedit.world.weather.WeatherTypes;
import com.sk89q.worldguard.LocalPlayer;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.session.MoveType;
import com.sk89q.worldguard.session.Session;
import com.sk89q.worldguard.session.SessionManager;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeLocalPlayer;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeWorlds;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.world.level.GameType;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** Les flags qui suivent un joueur : connexion, tick et déconnexion. La région couvre x = 0 à 2. */
@GameTestHolder("erinium_roleplay")
@PrefixGameTestTemplate(false)
public final class SessionGameTests {

    private static final String TEMPLATE = "vide";
    private static final String BATCH = "session";
    private static final BlockPos MIN = new BlockPos(0, 1, 0);
    private static final BlockPos MAX = new BlockPos(2, 4, 4);
    private static final BlockPos INSIDE = new BlockPos(1, 2, 2);
    private static final BlockPos OUTSIDE = new BlockPos(4, 2, 2);

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void gameModeAppliesAtLoginAndLeavesAtLogout(GameTestHelper helper) {
        try (RegionFixture region = region(helper, "gmlogin")) {
            region.region().setFlag(Flags.GAME_MODE, GameModes.ADVENTURE);
            SimulatedPlayer player = SimulatedPlayer.join(helper, "gm_login", INSIDE);
            GameType inside = player.gameMode.getGameModeForPlayer();
            player.close();
            helper.assertTrue(inside == GameType.ADVENTURE, "game-mode : pas applique a la connexion (" + inside + ")");
            helper.assertTrue(player.gameMode.getGameModeForPlayer() != GameType.ADVENTURE,
                    "game-mode : garde apres la deconnexion");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void gameModeFollowsTheBorder(GameTestHelper helper) {
        try (RegionFixture region = region(helper, "gmborder");
             SimulatedPlayer player = SimulatedPlayer.join(helper, "gm_border", OUTSIDE)) {
            region.region().setFlag(Flags.GAME_MODE, GameModes.ADVENTURE);
            player.setGameMode(GameType.SURVIVAL);
            LocalPlayer local = ForgeLocalPlayer.of(player);
            Session session = sessions().get(local);
            session.testMoveTo(local, at(helper, INSIDE), MoveType.TELEPORT, true);
            GameType inside = player.gameMode.getGameModeForPlayer();
            session.testMoveTo(local, at(helper, OUTSIDE), MoveType.TELEPORT, true);
            helper.assertTrue(inside == GameType.ADVENTURE, "game-mode : pas applique a l'entree (" + inside + ")");
            helper.assertTrue(player.gameMode.getGameModeForPlayer() == GameType.SURVIVAL,
                    "game-mode : pas rendu a la sortie");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void healAndFeedTickInTheRegion(GameTestHelper helper) {
        RegionFixture region = region(helper, "healfeed");
        region.region().setFlag(Flags.HEAL_AMOUNT, 2);
        region.region().setFlag(Flags.HEAL_DELAY, 0);
        region.region().setFlag(Flags.FEED_AMOUNT, 2);
        region.region().setFlag(Flags.FEED_DELAY, 0);
        SimulatedPlayer inside = hurt(SimulatedPlayer.join(helper, "heal_in", INSIDE));
        SimulatedPlayer outside = hurt(SimulatedPlayer.join(helper, "heal_out", OUTSIDE));
        helper.runAfterDelay(45, () -> {
            try (region; inside; outside) {
                helper.assertTrue(outside.getHealth() == 5.0F && outside.getFoodData().getFoodLevel() == 5,
                        "soin : le temoin a change");
                helper.assertTrue(inside.getHealth() > 5.0F, "heal : pas de soin");
                helper.assertTrue(inside.getFoodData().getFoodLevel() > 5, "feed : pas de repas");
                helper.succeed();
            }
        });
    }

    /** Un soin négatif qui vide la vie tue vraiment (message, butin), et pas seulement la barre. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void negativeHealKills(GameTestHelper helper) {
        RegionFixture region = region(helper, "drainlife");
        region.region().setFlag(Flags.HEAL_AMOUNT, -50);
        region.region().setFlag(Flags.HEAL_DELAY, 0);
        region.region().setFlag(Flags.MIN_HEAL, 0.0);
        SimulatedPlayer player = hurt(SimulatedPlayer.join(helper, "heal_kill", INSIDE));
        helper.runAfterDelay(45, () -> {
            try (region; player) {
                helper.assertTrue(!player.received(ClientboundPlayerCombatKillPacket.class).isEmpty(),
                        "soin negatif : le joueur n'est pas mort");
                helper.succeed();
            }
        });
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void timeAndWeatherLockHoldForThePlayer(GameTestHelper helper) {
        RegionFixture region = region(helper, "ambience");
        region.region().setFlag(Flags.TIME_LOCK, "6000");
        region.region().setFlag(Flags.WEATHER_LOCK, WeatherTypes.RAIN);
        SimulatedPlayer player = SimulatedPlayer.join(helper, "ambience", INSIDE);
        // Après plusieurs synchronisations d'heure du serveur, celle de la région doit rester la dernière reçue.
        helper.runAfterDelay(45, () -> {
            try (region; player) {
                List<ClientboundSetTimePacket> times = player.received(ClientboundSetTimePacket.class);
                helper.assertTrue(!times.isEmpty() && times.get(times.size() - 1).getDayTime() == -6000L,
                        "time-lock : l'heure n'est pas figee");
                helper.assertTrue(lastEvent(player, ClientboundGameEventPacket.RAIN_LEVEL_CHANGE) == 1.0F,
                        "weather-lock : pas de pluie pour le joueur");
                helper.succeed();
            }
        });
    }

    /** Un joueur fictif d'un mod n'a ni session ni flags de joueur ; ses droits de contournement restent. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void fakePlayerGetsNoSession(GameTestHelper helper) {
        LocalPlayer fake = ForgeLocalPlayer.of(GameTestPlayers.stranger(helper, "fake_session"));
        LocalPlayer admin = ForgeLocalPlayer.of(GameTestPlayers.admin(helper, "fake_admin"));
        boolean stranger = sessions().hasBypass(fake, ForgeWorlds.world(helper.getLevel()));
        boolean allowed = sessions().hasBypass(admin, ForgeWorlds.world(helper.getLevel()));
        helper.assertTrue(!stranger && allowed, "contournement des joueurs fictifs");
        helper.assertTrue(sessions().getIfPresent(fake) == null && sessions().getIfPresent(admin) == null,
                "une session a ete ouverte pour un joueur fictif");
        helper.succeed();
    }

    private static float lastEvent(SimulatedPlayer player, ClientboundGameEventPacket.Type type) {
        float value = Float.NaN;
        for (ClientboundGameEventPacket packet : player.received(ClientboundGameEventPacket.class)) {
            if (packet.getEvent() == type) {
                value = packet.getParam();
            }
        }
        return value;
    }

    private static SimulatedPlayer hurt(SimulatedPlayer player) {
        player.setGameMode(GameType.SURVIVAL);
        player.setHealth(5.0F);
        player.getFoodData().setFoodLevel(5);
        return player;
    }

    private static SessionManager sessions() {
        return WorldGuard.getInstance().getPlatform().getSessionManager();
    }

    private static Location at(GameTestHelper helper, BlockPos relative) {
        BlockPos pos = helper.absolutePos(relative);
        return new Location(ForgeWorlds.world(helper.getLevel()), pos.getX() + 0.5, pos.getY(),
                pos.getZ() + 0.5);
    }

    private static RegionFixture region(GameTestHelper helper, String id) {
        return RegionFixture.define(helper, id, MIN, MAX);
    }
}
