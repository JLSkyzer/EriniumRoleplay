package fr.eriniumgroup.roleplay.dev;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import fr.eriniumgroup.roleplay.character.CharacterService;
import fr.eriniumgroup.roleplay.character.data.CharacterData;
import fr.eriniumgroup.roleplay.character.data.CharacterRecord;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Le côté serveur de l'essai à deux joueurs ({@code -Derinium.probe=duo-serveur}, lancement {@code runServerDuo}) : un
 * serveur dédié en mode hors ligne, où la connexion et les personnages s'activent d'eux-mêmes. Il place les joueurs, donne
 * et retire le rang par les commandes de erinium_rank_renewed, et s'arrête quand les deux sont partis. Verdict dans
 * {@code duo-serveur.json}.
 */
@Mod.EventBusSubscriber(modid = "erinium_roleplay")
public final class DuoServerFlow {
    private static final Logger LOG = LogManager.getLogger("erinium-duo");

    private record Step(int delay, BooleanSupplier ready, Runnable action) {
    }

    private static final Deque<Step> STEPS = new ArrayDeque<>();
    private static final Set<String> SAID = new HashSet<>();
    private static final JsonObject RESULTS = new JsonObject();
    private static MinecraftServer server;
    private static int waited;
    private static int empty;
    private static boolean joined;
    private static boolean failed;
    private static boolean done;
    private static String brunoHair;

    private DuoServerFlow() {
    }

    private static boolean active() {
        return ProbeConfig.duoServer();
    }

    @SubscribeEvent
    public static void onChat(ServerChatEvent event) {
        if (active()) {
            SAID.add(event.getRawText());
        }
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent event) {
        if (!active() || done || event.phase != TickEvent.Phase.END) {
            return;
        }
        if (server == null) {
            server = event.getServer();
            script();
        }
        int players = server.getPlayerList().getPlayerCount();
        joined |= players > 0;
        empty = joined && players == 0 ? empty + 1 : 0;
        Step step = STEPS.peek();
        if (step == null || empty > 20 * 30) {
            done = true;
            if (step != null && STEPS.size() > 1) {
                check("les joueurs sont restés jusqu'à la fin", false);
            }
            write();
            server.halt(false);
            return;
        }
        if (!step.ready().getAsBoolean()) {
            return;
        }
        if (++waited >= step.delay()) {
            waited = 0;
            STEPS.poll();
            try {
                step.action().run();
            } catch (RuntimeException e) {
                LOG.error("[duo] serveur : étape en échec", e);
                check("étape sans erreur", false);
            }
        }
    }

    private static void script() {
        then(1, () -> {
            server.overworld().setDayTime(5500);
            server.overworld().getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
            server.overworld().getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
            server.overworld().setWeatherParameters(1_000_000, 0, false, false);
        });
        when(40, () -> playing(DuoScript.ALICE) && playing(DuoScript.BRUNO), () -> {
            check("les deux joueurs ont un personnage", record(DuoScript.ALICE) != null && record(DuoScript.BRUNO) != null);
            player(DuoScript.ALICE).teleportTo(server.overworld(), 0.5, -60, 0.5, 0, 4);
            player(DuoScript.BRUNO).teleportTo(server.overworld(), 0.5, -60, 3.2, 180, 4);
            brunoHair = record(DuoScript.BRUNO).appearance().hair();
        });
        announce(20, () -> true, DuoScript.FACE);
        announce(30, () -> SAID.contains(DuoScript.THANKS_ALICE), DuoScript.BRUNO_SHOWS);
        announce(30, () -> SAID.contains(DuoScript.THANKS_BRUNO), DuoScript.NO_RIGHT);
        announce(30, () -> SAID.contains(DuoScript.NOTHING), DuoScript.CHECKED);
        when(60, () -> true, () -> {
            command("rank create staff");
            command("rank perm set staff erinium_roleplay.character.adminskin true");
            command("rank give " + DuoScript.ALICE + " staff");
        });
        announce(5, () -> true, DuoScript.RANKED);
        when(30, () -> SAID.contains(DuoScript.NEW_LOOK), () -> check("retouche enregistrée par le serveur",
                !record(DuoScript.BRUNO).appearance().hair().equals(brunoHair)));
        announce(1, () -> true, DuoScript.CHANGED);
        when(30, () -> SAID.contains(DuoScript.NICE), () -> command("rank remove " + DuoScript.ALICE + " staff"));
        announce(5, () -> true, DuoScript.UNRANKED);
        announce(40, () -> SAID.contains(DuoScript.NOTED), DuoScript.RECONNECT);
        announce(100, () -> SAID.contains(DuoScript.BACK) && playing(DuoScript.BRUNO), DuoScript.END);
        when(20, () -> server.getPlayerList().getPlayerCount() == 0, () -> LOG.info("[duo] les deux joueurs sont partis"));
    }

    private static void when(int delay, BooleanSupplier ready, Runnable action) {
        STEPS.add(new Step(delay, ready, action));
    }

    private static void then(int delay, Runnable action) {
        when(delay, () -> true, action);
    }

    private static void announce(int delay, BooleanSupplier ready, String phrase) {
        when(delay, ready, () -> {
            LOG.info("[duo] {}", phrase);
            server.getPlayerList().broadcastSystemMessage(Component.literal(phrase), false);
        });
    }

    private static ServerPlayer player(String name) {
        return server.getPlayerList().getPlayerByName(name);
    }

    private static boolean playing(String name) {
        ServerPlayer player = player(name);
        return player != null && CharacterService.stage(player) == CharacterService.Stage.PLAYING;
    }

    private static CharacterRecord record(String name) {
        return CharacterData.get(server).account(player(name).getUUID()).active();
    }

    private static void command(String line) {
        int result = server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), line);
        check("commande « " + line + " »", result > 0);
    }

    private static void check(String name, boolean ok) {
        RESULTS.addProperty(name, ok);
        failed |= !ok;
        LOG.info("[duo] serveur : {} : {}", name, ok ? "oui" : "NON");
    }

    private static void write() {
        RESULTS.addProperty("verdict", failed ? "FAIL" : "PASS");
        try {
            Files.writeString(new File(server.getServerDirectory(), "duo-serveur.json").toPath(),
                    new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(RESULTS),
                    StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOG.error("[duo] duo-serveur.json non écrit", e);
        }
    }
}
