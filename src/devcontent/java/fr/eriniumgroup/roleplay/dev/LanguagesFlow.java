package fr.eriniumgroup.roleplay.dev;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import fr.eriniumgroup.roleplay.client.web.mcef.MCEF;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.glfw.GLFW;

/**
 * Les textes du jeu dans les deux langues ({@code -Derinium.probe=langues}, lancement {@code runClientLangues}) : dans un
 * monde plat, les mêmes commandes {@code /rg}, la page des régions et un refus de protection sont joués en français puis
 * en anglais, sans relancer le jeu. Chaque message reçu est noté tel que le client l'affiche dans {@code langues.json},
 * avec ceux où une clé est restée brute ; des captures sont prises à chaque étape, les images d'un film dans
 * {@code screenshots/film}. N'écoute ni la souris ni le clavier de la machine.
 */
@Mod.EventBusSubscriber(modid = "erinium_roleplay", value = Dist.CLIENT)
public final class LanguagesFlow extends Scenario {
    private static final Logger LOG = LogManager.getLogger("erinium-langues");
    /** Une clé de traduction affichée telle quelle. */
    private static final Pattern RAW_KEY = Pattern.compile("\\b(rg|wg|auth|cadastre|protection)(\\.[a-z0-9_]+)+");
    private static final int MENU_LIMIT = 20 * 240;

    private static LanguagesFlow flow;
    private static boolean finished;
    private static int menuTicks;

    private final JsonObject results = new JsonObject();
    private final JsonArray rawKeys = new JsonArray();
    private String language;
    private CompletableFuture<Void> reload;

    private LanguagesFlow() {
        then(1, m -> {
            GLFW.glfwSetWindowSize(m.getWindow().getWindow(), 1280, 720);
            m.options.pauseOnLostFocus = false;
            m.getTutorial().setStep(TutorialSteps.NONE);
            m.options.guiScale().set(2);
            m.options.chatHeightFocused().set(1.0);
            m.options.chatWidth().set(1.0);
            m.resizeDisplay();
            PageRegionFlow.createWorld(m);
        });
        when(60, m -> m.player != null && m.level != null && m.screen == null, m -> server(m, PageRegionFlow::prepare));
        then(60, m -> {
            new File(m.gameDirectory, "screenshots/film").mkdirs();
        });
        for (String code : List.of("fr_fr", "en_us")) {
            play(code);
        }
    }

    private void play(String code) {
        then(10, m -> {
            language = null;
            m.getLanguageManager().setSelected(code);
            m.options.languageCode = code;
            reload = m.reloadResourcePacks();
        });
        when(30, m -> reload.isDone() && m.getOverlay() == null, m -> {
            language = code;
            results.add(code, new JsonArray());
            filming = true;
            server(m, server -> {
                ServerPlayer player = server.getPlayerList().getPlayers().get(0);
                server.getPlayerList().op(player.getGameProfile());
                player.teleportTo(server.overworld(), 9.5, -60, 9.5, 135, 20);
            });
        });

        commands(code + "-aide", "rg");
        commands(code + "-info", "rg info mairie");
        commands(code + "-flags", "rg flag mairie pvp deny", "rg flag mairie pvp peutetre",
                "rg setpriority mairie abc");
        commands(code + "-divers", "rg list", "rg info nulle_part", "rg bypass", "rg bypass");

        then(20, m -> pressF6());
        then(60, m -> run(m, CURSEUR));
        click("[data-region=\"mairie\"]", 30);
        capture(code + "-cadastre-general");
        click("[data-onglet=\"regles\"]", 30);
        capture(code + "-cadastre-regles");
        click("[data-onglet=\"personnes\"]", 30);
        capture(code + "-cadastre-personnes");
        click("[data-onglet=\"general\"]", 30);
        click("[data-action=\"voir\"]", 40);
        then(40, m -> PageProbe.capturer(m, code + "-voir-en-jeu"));

        // Sans les droits d'opérateur : le refus de casser un bloc, puis la page vue par un propriétaire.
        then(20, m -> server(m, server -> server.getPlayerList()
                .deop(server.getPlayerList().getPlayers().get(0).getGameProfile())));
        then(30, m -> m.gameMode.startDestroyBlock(new BlockPos(9, -61, 9), Direction.UP));
        then(15, m -> PageProbe.capturer(m, code + "-refus"));
        then(40, m -> pressF6());
        then(60, m -> run(m, CURSEUR));
        capture(code + "-cadastre-proprietaire");
        then(10, m -> {
            if (m.screen != null) {
                m.screen.onClose();
            }
        });
    }

    /** Les commandes à la suite, puis le chat ouvert et photographié : lui seul. */
    private void commands(String name, String... commands) {
        then(10, m -> m.gui.getChat().clearMessages(false));
        for (String command : commands) {
            then(15, m -> m.player.connection.sendCommand(command));
        }
        then(30, m -> m.setScreen(new ChatScreen("")));
        then(15, m -> PageProbe.capturer(m, name));
        then(15, m -> m.setScreen(null));
    }

    private void capture(String name) {
        then(30, m -> PageProbe.capturer(m, name));
    }

    private void heard(String text, boolean overlay) {
        if (language == null) {
            return;
        }
        results.getAsJsonArray(language).add((overlay ? "[barre] " : "") + text);
        if (RAW_KEY.matcher(text).find()) {
            rawKeys.add(language + " : " + text);
        }
    }

    private void finish(Minecraft minecraft, String failure) {
        finished = true;
        if (failure != null) {
            results.addProperty("echec", failure);
        }
        results.add("cles_brutes", rawKeys);
        try {
            Files.writeString(new File(minecraft.gameDirectory, "langues.json").toPath(),
                    new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(results),
                    StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOG.error("[langues] langues.json non ecrit", e);
        }
        LOG.info("[langues] cles brutes : {}", rawKeys.size());
        LOG.info("[langues] fini");
        minecraft.stop();
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (!ProbeConfig.languages() || event.phase != TickEvent.Phase.END || finished) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (flow == null) {
            if (!(minecraft.screen instanceof TitleScreen) || minecraft.getOverlay() != null || !MCEF.isInitialized()) {
                if (++menuTicks > MENU_LIMIT) {
                    finished = true;
                    LOG.error("[langues] menu titre jamais atteint");
                    minecraft.stop();
                }
                return;
            }
            flow = new LanguagesFlow();
        }
        try {
            if (flow.tick(minecraft)) {
                flow.finish(minecraft, null);
            }
        } catch (Throwable t) {
            LOG.error("[langues] echec", t);
            flow.finish(minecraft, t.toString());
        }
    }

    @SubscribeEvent
    public static void onMessage(ClientChatReceivedEvent.System event) {
        if (ProbeConfig.languages() && flow != null && !finished) {
            flow.heard(event.getMessage().getString(), event.isOverlay());
        }
    }
}
