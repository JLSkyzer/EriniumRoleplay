package fr.eriniumgroup.roleplay.dev;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.Window;
import fr.eriniumgroup.mcef.client.MCEF;
import fr.eriniumgroup.mcef.client.MCEFBrowser;
import fr.eriniumgroup.mcef.client.web.WebScreen;
import fr.eriniumgroup.roleplay.auth.AuthConfig;
import fr.eriniumgroup.roleplay.auth.AuthFeature;
import fr.eriniumgroup.roleplay.auth.data.Account;
import fr.eriniumgroup.roleplay.auth.data.PasswordHasher;
import fr.eriniumgroup.roleplay.auth.logic.AuthRules;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.glfw.GLFW;

/**
 * Le parcours de connexion de bout en bout, avec un vrai client et sa vraie page ({@code -Derinium.probe=auth},
 * lancement {@code runClientAuth}) : la page s'ouvre au gel, Échap n'y change rien, l'inscription est tapée comme au
 * clavier (accents, AltGr), le joueur est libéré, {@code /motdepasse} ouvre une page fermable, des mots de passe faux
 * jusqu'au verrou. Chaque vérification écrit {@code [auth] <nom> : true|false} et {@code auth.json} ; des captures sont
 * prises aux moments clés, et les images du film dans {@code screenshots/film}. N'écoute ni la souris ni le clavier de
 * la machine : tout passe par les méthodes de l'écran.
 */
@Mod.EventBusSubscriber(modid = "erinium_roleplay", value = Dist.CLIENT)
public final class AuthFlow {
    private static final Logger LOG = LogManager.getLogger("erinium-auth-flow");
    /** Des accents, et trois caractères qui demandent AltGr sur un clavier AZERTY. */
    private static final String PASSWORD = "Zéro@Tib#9€x";
    private static final String WRONG = "Mauvais-mdp-1";
    private static final String NEXT = "Nouveau-mdp-77";
    private static final int MAX_WAIT = 20 * 120;

    private static AuthFlow flow;
    private static boolean finished;

    private record Step(int delay, Predicate<Minecraft> ready, Consumer<Minecraft> action) {
    }

    private final Deque<Step> steps = new ArrayDeque<>();
    private final JsonObject results = new JsonObject();
    private int waited;
    private int ticks;
    private int frame;
    private boolean filming;
    private int attempts;
    private boolean lockShot;

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (!ProbeConfig.auth() || event.phase != TickEvent.Phase.END || finished) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        try {
            if (flow == null) {
                flow = new AuthFlow();
            }
            if (flow.tick(minecraft)) {
                flow.finish(minecraft);
            }
        } catch (Throwable t) {
            LOG.error("[auth] echec", t);
            if (flow != null) {
                flow.results.addProperty("echec", String.valueOf(t));
                flow.finish(minecraft);
            }
        }
    }

    /** La seconde ligne que l'écran montrerait sans navigateur (méthode protégée de la bibliothèque, lue par réflexion). */
    private static boolean attenteDitDeQuitter(Screen screen) {
        try {
            Method hint = screen.getClass().getDeclaredMethod("unavailableHint");
            hint.setAccessible(true);
            return ((Component) hint.invoke(screen)).getString()
                    .equals(I18n.get("gui.erinium_roleplay.web.patienter"));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private AuthFlow() {
        // Le menu titre prêt et Chromium démarré, puis un monde plat où le module est forcé : sans cela, un monde solo
        // n'est pas un serveur dédié en mode hors ligne et la connexion par mot de passe resterait éteinte.
        when(20, m -> m.screen instanceof TitleScreen && m.getOverlay() == null && MCEF.isInitialized(), m -> {
            m.options.pauseOnLostFocus = false;
            AuthConfig.forceForTests(Boolean.TRUE);
            GLFW.glfwSetWindowSize(m.getWindow().getWindow(), 1280, 720);
            createWorld(m);
        });
        when(40, m -> m.player != null && m.level != null && m.screen instanceof WebScreen, m -> {
            new File(m.gameDirectory, "screenshots/film").mkdirs();
            filming = true;
            note("la page s'ouvre au gel", true);
            server(m, s -> note("le joueur est gele", AuthFeature.frozen(player(s))));
        });
        then(60, m -> capture(m, "1-inscription"));
        then(1, m -> note("page retenue : l'attente des natifs dit qu'Echap quitte le serveur",
                attenteDitDeQuitter(m.screen)));

        then(5, m -> m.screen.keyPressed(GLFW.GLFW_KEY_ESCAPE, GLFW.glfwGetKeyScancode(GLFW.GLFW_KEY_ESCAPE), 0));
        then(15, m -> note("echap sans effet", m.screen instanceof WebScreen));

        // Inscription : deux fois le mot de passe, tapé comme au clavier, puis Entrée.
        focus("#input-1");
        type(PASSWORD);
        focus("#input-2");
        type(PASSWORD);
        then(20, m -> capture(m, "2-saisie"));
        enter(10);
        when(30, m -> m.screen == null, m -> note("la page se ferme a la connexion", true));
        then(10, m -> server(m, s -> {
            ServerPlayer player = player(s);
            Account account = AuthFeature.storeForTests(s).find(AuthRules.key(player.getGameProfile().getName())).orElse(null);
            note("le compte existe", account != null);
            note("le mot de passe tape (accents, AltGr) est enregistre tel quel",
                    account != null && PasswordHasher.verify(PASSWORD.toCharArray(), account.hash()));
            note("le joueur est libere", !AuthFeature.frozen(player));
        }));
        then(40, m -> capture(m, "3-connecte"));

        // /motdepasse : page fermable ; Échap la ferme.
        then(10, m -> m.player.connection.sendCommand("motdepasse"));
        when(30, m -> m.screen instanceof WebScreen, m -> note("/motdepasse ouvre la page", true));
        then(50, m -> capture(m, "4-changement"));
        then(5, m -> m.screen.keyPressed(GLFW.GLFW_KEY_ESCAPE, GLFW.glfwGetKeyScancode(GLFW.GLFW_KEY_ESCAPE), 0));
        then(20, m -> note("echap ferme la page de changement volontaire", m.screen == null));

        // Mots de passe faux jusqu'au verrou (cinq échecs de ce couple pseudo-adresse).
        then(5, m -> wrongAttempt());
        when(1, m -> true, m -> verifyLock(m));
    }

    /** Une tentative de changement avec un faux mot de passe actuel, puis la suite de la boucle. */
    private void wrongAttempt() {
        attempts++;
        Deque<Step> insert = new ArrayDeque<>();
        insert.add(new Step(10, m -> true, m -> m.player.connection.sendCommand("motdepasse")));
        insert.add(new Step(30, m -> m.screen instanceof WebScreen, m -> focusNow(m, "#input-1")));
        for (char c : WRONG.toCharArray()) {
            insert.add(new Step(1, m -> true, m -> m.screen.charTyped(c, 0)));
        }
        insert.add(new Step(2, m -> true, m -> focusNow(m, "#input-2")));
        for (char c : NEXT.toCharArray()) {
            insert.add(new Step(1, m -> true, m -> m.screen.charTyped(c, 0)));
        }
        insert.add(new Step(2, m -> true, m -> focusNow(m, "#input-3")));
        for (char c : NEXT.toCharArray()) {
            insert.add(new Step(1, m -> true, m -> m.screen.charTyped(c, 0)));
        }
        insert.add(new Step(10, m -> true, m -> pressEnter(m)));
        // Le temps que le serveur réponde (le calcul du hachage dure) et que la page affiche le résultat.
        insert.add(new Step(100, m -> true, m -> {
            if (attempts == 3) {
                capture(m, "5-mauvais-mdp");
            }
            if (lockShot) {
                capture(m, "6-verrou");
                filming = false;
            }
        }));
        insert.add(new Step(5, m -> true, m -> m.screen.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0)));
        insert.add(new Step(5, m -> true, m -> {
            if (!locked(m) && attempts < 12) {
                wrongAttempt();
            }
        }));
        insert.descendingIterator().forEachRemaining(steps::addFirst);
    }

    private static boolean locked(Minecraft minecraft) {
        MinecraftServer server = minecraft.getSingleplayerServer();
        ServerPlayer player = player(server);
        String address = String.valueOf(player.connection.getRemoteAddress()).toLowerCase(java.util.Locale.ROOT);
        return !AuthFeature.policyForTests(server).canTry(AuthRules.key(player.getGameProfile().getName()), address).allowed();
    }

    private void verifyLock(Minecraft minecraft) {
        note("le verrou tombe apres des mots de passe faux (tentatives : " + attempts + ")", locked(minecraft));
        // Une tentative de plus, verrouillée cette fois : la page doit dire que c'est trop d'essais.
        lockShot = true;
        wrongAttempt();
    }

    /** Vrai quand tout est joué. */
    private boolean tick(Minecraft minecraft) {
        if (filming && ++ticks % 2 == 0) {
            Screenshot.grab(minecraft.gameDirectory, String.format("film/f%05d.png", frame++),
                    minecraft.getMainRenderTarget(), message -> { });
        }
        Step step = steps.peek();
        if (step == null) {
            return true;
        }
        if (!step.ready().test(minecraft)) {
            if (++waited > MAX_WAIT) {
                throw new IllegalStateException("condition jamais remplie, etapes restantes : " + steps.size());
            }
            return false;
        }
        waited++;
        if (waited >= step.delay()) {
            waited = 0;
            steps.poll();
            step.action().accept(minecraft);
        }
        return false;
    }

    private void finish(Minecraft minecraft) {
        finished = true;
        try {
            Files.writeString(new File(minecraft.gameDirectory, "auth.json").toPath(),
                    new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(results),
                    StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOG.error("[auth] auth.json non ecrit", e);
        }
        LOG.info("[auth] fini");
        minecraft.stop();
    }

    /* ---- Écriture du scénario ---- */

    private void when(int wait, Predicate<Minecraft> ready, Consumer<Minecraft> action) {
        steps.add(new Step(wait, ready, action));
    }

    private void then(int wait, Consumer<Minecraft> action) {
        when(wait, m -> true, action);
    }

    private void focus(String selector) {
        then(10, m -> focusNow(m, selector));
    }

    private static void focusNow(Minecraft minecraft, String selector) {
        run(minecraft, "document.querySelector('" + selector + "').focus();");
    }

    private void type(String text) {
        for (char c : text.toCharArray()) {
            then(2, m -> write(m, c));
        }
    }

    private void enter(int after) {
        then(10, AuthFlow::pressEnter);
        then(after, m -> { });
    }

    private static void pressEnter(Minecraft minecraft) {
        int code = GLFW.glfwGetKeyScancode(GLFW.GLFW_KEY_ENTER);
        minecraft.screen.keyPressed(GLFW.GLFW_KEY_ENTER, code, 0);
        minecraft.screen.keyReleased(GLFW.GLFW_KEY_ENTER, code, 0);
    }

    /**
     * Un caractère comme le donne un clavier AZERTY sous Windows : avec AltGr, le jeu reçoit d'abord Ctrl gauche,
     * Alt droite et la touche (nommée d'après le clavier américain), puis le caractère composé.
     */
    private static void write(Minecraft minecraft, char c) {
        int key = c == '@' ? GLFW.GLFW_KEY_0 : c == '#' ? GLFW.GLFW_KEY_3 : c == '€' ? GLFW.GLFW_KEY_E : 0;
        if (key == 0) {
            minecraft.screen.charTyped(c, 0);
            return;
        }
        int altGr = GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_ALT;
        press(minecraft, GLFW.GLFW_KEY_LEFT_CONTROL, GLFW.GLFW_MOD_CONTROL);
        press(minecraft, GLFW.GLFW_KEY_RIGHT_ALT, altGr);
        press(minecraft, key, altGr);
        minecraft.screen.charTyped(c, altGr);
        release(minecraft, key, altGr);
        release(minecraft, GLFW.GLFW_KEY_RIGHT_ALT, GLFW.GLFW_MOD_CONTROL);
        release(minecraft, GLFW.GLFW_KEY_LEFT_CONTROL, 0);
    }

    private static void press(Minecraft minecraft, int key, int modifiers) {
        minecraft.screen.keyPressed(key, GLFW.glfwGetKeyScancode(key), modifiers);
    }

    private static void release(Minecraft minecraft, int key, int modifiers) {
        minecraft.screen.keyReleased(key, GLFW.glfwGetKeyScancode(key), modifiers);
    }

    /* ---- Jeu ---- */

    private static void server(Minecraft minecraft, Consumer<MinecraftServer> action) {
        MinecraftServer server = minecraft.getSingleplayerServer();
        server.execute(() -> action.accept(server));
    }

    private static ServerPlayer player(MinecraftServer server) {
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        return players.get(0);
    }

    private static void run(Minecraft minecraft, String script) {
        MCEFBrowser browser = ((WebScreen) minecraft.screen).browser();
        browser.executeJavaScript(script, browser.getURL(), 0);
    }

    private synchronized void note(String name, boolean ok) {
        results.addProperty(name, ok);
        LOG.info("[auth] {} : {}", name, ok);
    }

    private static void capture(Minecraft minecraft, String name) {
        Screenshot.grab(minecraft.gameDirectory, name + ".png", minecraft.getMainRenderTarget(),
                message -> LOG.info("[auth] capture {}", name));
    }

    private static void createWorld(Minecraft minecraft) {
        minecraft.createWorldOpenFlows().createFreshLevel("auth-" + System.currentTimeMillis(),
                new LevelSettings("auth", GameType.CREATIVE, false, Difficulty.PEACEFUL, false, new GameRules(),
                        WorldDataConfiguration.DEFAULT),
                new WorldOptions(2026L, false, false),
                access -> access.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions());
    }
}
