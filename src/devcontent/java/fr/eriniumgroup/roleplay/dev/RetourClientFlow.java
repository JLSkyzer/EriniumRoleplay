package fr.eriniumgroup.roleplay.dev;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import fr.eriniumgroup.roleplay.client.web.WebScreen;
import fr.eriniumgroup.roleplay.client.web.mcef.MCEF;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.glfw.GLFW;

/**
 * La reconnexion par adresse avec un vrai client ({@code -Derinium.probe=retour}, lancement {@code runClientRetour}) sur
 * un serveur dédié hors ligne : inscription par la page, retour sans page, {@code /deconnexion}, page redemandée, puis
 * retour sans page de nouveau. Verdict dans {@code retour.json}, captures dans {@code screenshots}. N'écoute ni la
 * souris ni le clavier de la machine.
 */
@Mod.EventBusSubscriber(modid = "erinium_roleplay", value = Dist.CLIENT)
public final class RetourClientFlow extends Scenario {
    private static final Logger LOG = LogManager.getLogger("erinium-retour");
    /** Mot de passe d'essai du compte, sur le serveur jetable de l'essai. */
    private static final String PASSWORD = "Retour-essai-2026";
    /** Les clés des messages système reçus depuis la dernière connexion. */
    private static final Set<String> HEARD = new HashSet<>();

    private static RetourClientFlow flow;
    private static boolean finished;

    private final JsonObject results = new JsonObject();
    private boolean failed;
    /** La page du mot de passe s'est-elle montrée depuis la dernière connexion ? */
    private boolean asked;
    /** Ticks passés en jeu depuis la dernière connexion. */
    private int inGame;

    private RetourClientFlow() {
        then(1, m -> {
            GLFW.glfwSetWindowSize(m.getWindow().getWindow(), 1280, 720);
            m.options.pauseOnLostFocus = false;
            m.getTutorial().setStep(TutorialSteps.NONE);
            m.options.guiScale().set(2);
            m.resizeDisplay();
            connect(m);
        });

        when(40, RetourClientFlow::passwordPage, m -> check("1. première arrivée : la page du mot de passe", true));
        capture("1-premiere-arrivee");
        password(2);
        when(40, m -> m.screen == null && m.player != null, m -> check("2. compte créé, page fermée", true));

        rejoin();
        resumed("3. reconnexion depuis la même adresse : aucune page de mot de passe");
        capture("2-retour-sans-mot-de-passe");

        then(10, m -> m.player.connection.sendCommand("deconnexion"));
        when(20, m -> HEARD.contains("auth.cmd.logout.ok"), m -> check("4. /deconnexion confirme l'oubli", true));
        capture("3-deconnexion");

        rejoin();
        when(60, RetourClientFlow::passwordPage, m -> check("5. après /deconnexion, le mot de passe est redemandé", true));
        capture("4-redemande");
        password(1);
        when(40, m -> m.screen == null && m.player != null, m -> check("6. mot de passe saisi, en jeu", true));

        rejoin();
        resumed("7. le mot de passe saisi retient de nouveau l'adresse");
        capture("5-retour");
        then(40, m -> {
        });
    }

    private void rejoin() {
        then(40, m -> {
            m.level.disconnect();
            m.clearLevel(new TitleScreen());
        });
        then(60, this::connect);
    }

    /** Cinq secondes en jeu : le temps qu'une page de mot de passe arrive, si le serveur en demandait une. */
    private void resumed(String name) {
        when(1, m -> inGame >= 100, m -> {
            check(name, !asked && m.screen == null);
            check(name + " (le joueur en est prévenu)", HEARD.contains("auth.remember.resumed"));
        });
    }

    private void password(int fields) {
        then(30, m -> run(m, CURSEUR));
        for (int field = 1; field <= fields; field++) {
            int number = field;
            then(10, m -> run(m, "document.querySelector('#input-" + number + "').focus();"));
            for (char c : PASSWORD.toCharArray()) {
                then(2, m -> m.screen.charTyped(c, 0));
            }
        }
        then(20, m -> {
            int code = GLFW.glfwGetKeyScancode(GLFW.GLFW_KEY_ENTER);
            m.screen.keyPressed(GLFW.GLFW_KEY_ENTER, code, 0);
            m.screen.keyReleased(GLFW.GLFW_KEY_ENTER, code, 0);
        });
    }

    private void connect(Minecraft minecraft) {
        HEARD.clear();
        asked = false;
        inGame = 0;
        String address = System.getProperty("erinium.adresse");
        ConnectScreen.startConnecting(new TitleScreen(), minecraft, ServerAddress.parseString(address),
                new ServerData("essai de reconnexion", address, false), false);
    }

    private static boolean passwordPage(Minecraft minecraft) {
        return minecraft.player != null && minecraft.screen instanceof WebScreen;
    }

    private void capture(String name) {
        then(20, m -> PageProbe.capturer(m, name));
    }

    @Override
    int patience() {
        return 20 * 180;
    }

    private void check(String name, boolean ok) {
        results.addProperty(name, ok);
        failed |= !ok;
        LOG.info("[retour] {} : {}", name, ok ? "oui" : "NON");
    }

    private void finish(Minecraft minecraft, String failure) {
        finished = true;
        if (failure != null) {
            results.addProperty("echec", failure);
        }
        results.addProperty("verdict", failure == null && !failed ? "PASS" : "FAIL");
        try {
            Files.writeString(new File(minecraft.gameDirectory, "retour.json").toPath(),
                    new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(results),
                    StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOG.error("[retour] retour.json non écrit", e);
        }
        LOG.info("[retour] fini : {}", results.get("verdict").getAsString());
        minecraft.stop();
    }

    @SubscribeEvent
    public static void onSystemChat(ClientChatReceivedEvent.System event) {
        if (ProbeConfig.retour() && event.getMessage().getContents() instanceof TranslatableContents translatable) {
            HEARD.add(translatable.getKey());
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (!ProbeConfig.retour() || event.phase != TickEvent.Phase.END || finished) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.getToasts().clear();
        if (flow == null) {
            if (!(minecraft.screen instanceof TitleScreen) || minecraft.getOverlay() != null || !MCEF.isInitialized()) {
                return;
            }
            flow = new RetourClientFlow();
        }
        try {
            if (minecraft.screen instanceof DisconnectedScreen) {
                throw new IllegalStateException("le serveur a coupé la connexion");
            }
            flow.asked |= passwordPage(minecraft);
            flow.inGame = minecraft.player != null && minecraft.level != null ? flow.inGame + 1 : 0;
            if (flow.tick(minecraft)) {
                flow.finish(minecraft, null);
            }
        } catch (Throwable t) {
            LOG.error("[retour] échec", t);
            flow.finish(minecraft, t.toString());
        }
    }
}
