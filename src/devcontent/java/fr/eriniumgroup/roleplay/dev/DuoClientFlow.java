package fr.eriniumgroup.roleplay.dev;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import fr.eriniumgroup.roleplay.character.CharacterFeature;
import fr.eriniumgroup.roleplay.character.appearance.Appearance;
import fr.eriniumgroup.roleplay.character.client.AppearanceStore;
import fr.eriniumgroup.roleplay.character.client.AppearanceTextures;
import fr.eriniumgroup.roleplay.character.client.CharacterScreen;
import fr.eriniumgroup.roleplay.client.web.WebScreen;
import fr.eriniumgroup.roleplay.client.web.mcef.MCEF;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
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
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.world.InteractionHand;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.glfw.GLFW;

/**
 * Un des deux vrais clients de l'essai à deux joueurs ({@code -Derinium.probe=duo}, lancements {@code runClientDuoA} et
 * {@code runClientDuoB}) : connexion au serveur d'essai, mot de passe, création du personnage, puis ce que chacun voit de
 * l'autre — apparence, carte montrée, retouche, reconnexion — et le droit donné par un rang. Le pseudo décide du rôle.
 * Verdict dans {@code duo.json}, images horodatées dans {@code screenshots/film} (les deux films s'assemblent sur
 * l'heure). N'écoute ni la souris ni le clavier de la machine.
 */
@Mod.EventBusSubscriber(modid = "erinium_roleplay", value = Dist.CLIENT)
public final class DuoClientFlow extends Scenario {
    private static final Logger LOG = LogManager.getLogger("erinium-duo");
    private static final Set<String> HEARD = new HashSet<>();

    private static DuoClientFlow flow;
    private static boolean finished;

    private final JsonObject results = new JsonObject();
    private final String other;
    private boolean failed;
    private String hairBefore;

    private DuoClientFlow(String me) {
        boolean alice = DuoScript.ALICE.equals(me);
        other = alice ? DuoScript.BRUNO : DuoScript.ALICE;
        start();
        create(alice);
        faceToFace();
        if (alice) {
            alice();
        } else {
            bruno();
        }
    }

    // ------------------------------------------------------------------------------------------------ parcours

    private void start() {
        then(1, m -> {
            GLFW.glfwSetWindowSize(m.getWindow().getWindow(), 1280, 720);
            m.options.pauseOnLostFocus = false;
            m.getTutorial().setStep(TutorialSteps.NONE);
            m.options.guiScale().set(2);
            m.resizeDisplay();
            new File(m.gameDirectory, "screenshots/film").mkdirs();
            filming = true;
            connect(m);
        });
        when(40, DuoClientFlow::passwordPage, m -> check("page du mot de passe à l'arrivée", true));
        password(2);
    }

    private void create(boolean alice) {
        when(40, m -> m.screen instanceof CharacterScreen, m -> run(m, CURSEUR));
        pause(40);
        click(".pills button:nth-child(" + (alice ? 2 : 1) + ")", 30);
        click(".swatches .swatch:nth-child(" + (alice ? 4 : 2) + ")", 20);
        click(".tabs button:nth-child(3)", 30);
        click(".scroll .group:nth-child(1) .choice:nth-child(" + (alice ? 4 : 2) + ")", 30);
        click(".scroll .group:nth-child(2) .swatch:nth-child(" + (alice ? 8 : 3) + ")", 20);
        if (!alice) {
            click(".tabs button:nth-child(4)", 30);
            click(".scroll .group:nth-child(1) .choice:nth-child(2)", 30);
        }
        click(".actions button:nth-child(3)", 40);
        field("first_name", alice ? "Inès" : "Bruno");
        field("last_name", alice ? "Valmont" : "Costa");
        field("day", alice ? "08" : "21");
        field("month", alice ? "03" : "11");
        field("year", alice ? "1994" : "1988");
        field("birth_place", alice ? "Saint-Étienne" : "Toulouse");
        pause(20);
        click("#submit", 40);
        when(20, m -> m.screen == null, m -> check("personnage créé, page fermée", ownSkin(m)));
    }

    private void faceToFace() {
        heard(DuoScript.FACE);
        when(60, m -> dressed(m, seen(m)), m -> check("voit l'autre avec son apparence et sa coiffure", true));
        capture("face-a-face");
        then(1, m -> m.options.fov().set(40));
        pause(50);
        capture("visage-de-l-autre");
        then(1, m -> m.options.fov().set(70));
        pause(20);
    }

    private void alice() {
        showCard();
        receiveCard("Bruno", "Costa", DuoScript.THANKS_BRUNO);

        heard(DuoScript.NO_RIGHT);
        then(30, m -> {
            check("sans rang, /adminskin n'est pas proposé", !hasCommand(m, "adminskin"));
            m.player.connection.sendCommand("adminskin " + other);
        });
        pause(60);
        capture("sans-droit");
        say(DuoScript.NOTHING);

        heard(DuoScript.RANKED);
        when(20, m -> hasCommand(m, "adminskin"), m -> {
            check("le rang fait apparaître /adminskin", true);
            hairBefore = hairOf(seen(m));
        });
        then(40, m -> m.player.connection.sendCommand("adminskin " + other));

        heard(DuoScript.CHANGED);
        when(60, m -> dressed(m, seen(m)) && !hairOf(seen(m)).equals(hairBefore),
                m -> check("voit la nouvelle coiffure de l'autre", true));
        capture("nouvelle-coiffure");
        then(1, m -> m.options.fov().set(40));
        pause(50);
        then(1, m -> m.options.fov().set(70));
        say(DuoScript.NICE);

        heard(DuoScript.UNRANKED);
        when(20, m -> !hasCommand(m, "adminskin"), m -> check("le rang retiré, /adminskin disparaît", true));
        say(DuoScript.NOTED);

        heard(DuoScript.END);
        when(20, m -> dressed(m, seen(m)), m -> check("revoit l'autre après sa reconnexion", true));
        capture("apres-reconnexion");
        pause(40);
    }

    private void bruno() {
        receiveCard("Inès", "Valmont", DuoScript.THANKS_ALICE);
        heard(DuoScript.BRUNO_SHOWS);
        showCard();

        heard(DuoScript.CHECKED);
        then(10, m -> check("sans rang, rien ne s'ouvre chez la cible", m.screen == null));

        when(30, m -> m.screen instanceof CharacterScreen, m -> {
            check("le rang permet à l'autre d'ouvrir ma retouche", true);
            run(m, CURSEUR);
        });
        pause(30);
        click(".tabs button:nth-child(3)", 30);
        click(".scroll .group:nth-child(1) .choice:nth-child(5)", 30);
        click(".scroll .group:nth-child(2) .swatch:nth-child(6)", 30);
        capture("retouche");
        click(".actions button:nth-child(3)", 40);
        when(20, m -> m.screen == null, m -> check("retouche enregistrée, page fermée", true));
        say(DuoScript.NEW_LOOK);

        heard(DuoScript.RECONNECT);
        then(40, m -> {
            m.level.disconnect();
            m.clearLevel(new TitleScreen());
        });
        then(60, DuoClientFlow::connect);
        when(40, DuoClientFlow::passwordPage, m -> check("mot de passe redemandé au retour", true));
        password(1);
        when(60, m -> m.screen == null && m.player != null && ownSkin(m) && dressed(m, seen(m)),
                m -> check("de retour : son personnage et celui de l'autre sont là", true));
        capture("apres-reconnexion");
        say(DuoScript.BACK);
        heard(DuoScript.END);
        pause(60);
    }

    // ------------------------------------------------------------------------------------------------ gestes

    /** La carte est la première de la barre ; clic droit sur l'autre joueur. */
    private void showCard() {
        then(40, m -> m.player.getInventory().selected = cardSlot(m));
        then(40, m -> m.gameMode.interact(m.player, seen(m), InteractionHand.MAIN_HAND));
    }

    private void receiveCard(String first, String last, String thanks) {
        when(20, m -> m.screen instanceof CharacterScreen, m -> {
            JsonObject card = card(m);
            check("carte reçue de l'autre, à son nom", card != null && first.equals(card.get("first_name").getAsString())
                    && last.equals(card.get("last_name").getAsString()));
            run(m, CURSEUR);
        });
        pause(70);
        capture("carte-recue");
        click(".veil button", 20);
        then(5, m -> check("carte refermée", m.screen == null));
        say(thanks);
    }

    private void password(int fields) {
        then(30, m -> run(m, CURSEUR));
        for (int field = 1; field <= fields; field++) {
            int number = field;
            then(10, m -> run(m, "document.querySelector('#input-" + number + "').focus();"));
            for (char c : DuoScript.PASSWORD.toCharArray()) {
                then(2, m -> m.screen.charTyped(c, 0));
            }
        }
        then(20, m -> {
            int code = GLFW.glfwGetKeyScancode(GLFW.GLFW_KEY_ENTER);
            m.screen.keyPressed(GLFW.GLFW_KEY_ENTER, code, 0);
            m.screen.keyReleased(GLFW.GLFW_KEY_ENTER, code, 0);
        });
    }

    private static void connect(Minecraft minecraft) {
        ConnectScreen.startConnecting(new TitleScreen(), minecraft, ServerAddress.parseString(DuoScript.ADDRESS),
                new ServerData("essai à deux", DuoScript.ADDRESS, false), false);
    }

    private static boolean passwordPage(Minecraft minecraft) {
        return minecraft.player != null && minecraft.screen instanceof WebScreen
                && !(minecraft.screen instanceof CharacterScreen);
    }

    private void heard(String phrase) {
        when(1, m -> HEARD.contains(phrase), m -> LOG.info("[duo] entendu : {}", phrase));
    }

    private void say(String phrase) {
        then(20, m -> m.player.connection.sendChat(phrase));
    }

    private void pause(int ticks) {
        then(ticks, m -> {
        });
    }

    private void field(String name, String text) {
        click("#f-" + name, 10);
        for (char c : text.toCharArray()) {
            then(2, m -> m.screen.charTyped(c, 0));
        }
    }

    private void capture(String name) {
        then(10, m -> PageProbe.capturer(m, name));
    }

    // ------------------------------------------------------------------------------------------------ ce qu'on voit

    private AbstractClientPlayer seen(Minecraft minecraft) {
        if (minecraft.level == null) {
            return null;
        }
        return minecraft.level.players().stream()
                .filter(p -> other.equals(p.getGameProfile().getName())).findFirst().orElse(null);
    }

    /** L'autre est là, porte son skin composé, et la texture de sa coiffure est prête chez ce client. */
    private static boolean dressed(Minecraft minecraft, AbstractClientPlayer player) {
        if (player == null || !"erinium_roleplay".equals(player.getSkinTextureLocation().getNamespace())) {
            return false;
        }
        Appearance a = AppearanceStore.of(player.getUUID());
        return a != null && (a.hair().isEmpty() || AppearanceTextures.hair(player.getUUID(), a.hair(), a) != null);
    }

    private static String hairOf(AbstractClientPlayer player) {
        Appearance a = player == null ? null : AppearanceStore.of(player.getUUID());
        return a == null ? "" : a.hair() + " " + a.hairColor();
    }

    private static boolean ownSkin(Minecraft minecraft) {
        return "erinium_roleplay".equals(minecraft.player.getSkinTextureLocation().getNamespace());
    }

    private static boolean hasCommand(Minecraft minecraft, String name) {
        return minecraft.player.connection.getCommands().getRoot().getChild(name) != null;
    }

    private static int cardSlot(Minecraft minecraft) {
        for (int slot = 0; slot < 9; slot++) {
            if (minecraft.player.getInventory().getItem(slot).is(CharacterFeature.IDENTITY_CARD.get())) {
                return slot;
            }
        }
        throw new IllegalStateException("pas de carte dans la barre");
    }

    private static JsonObject card(Minecraft minecraft) {
        try {
            Field state = CharacterScreen.class.getDeclaredField("state");
            state.setAccessible(true);
            JsonObject json = (JsonObject) state.get(minecraft.screen);
            return json.has("card") ? json.getAsJsonObject("card") : null;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    // ------------------------------------------------------------------------------------------------ banc

    @Override
    String frameName(int frame) {
        return String.format("t%013d", System.currentTimeMillis());
    }

    /** L'autre jeu peut mettre plusieurs minutes à démarrer. */
    @Override
    int patience() {
        return 20 * 240;
    }

    private void check(String name, boolean ok) {
        results.addProperty(name, ok);
        failed |= !ok;
        LOG.info("[duo] {} : {}", name, ok ? "oui" : "NON");
    }

    private void finish(Minecraft minecraft, String failure) {
        finished = true;
        if (failure != null) {
            results.addProperty("echec", failure);
        }
        results.addProperty("verdict", failure == null && !failed ? "PASS" : "FAIL");
        try {
            Files.writeString(new File(minecraft.gameDirectory, "duo.json").toPath(),
                    new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(results),
                    StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOG.error("[duo] duo.json non écrit", e);
        }
        LOG.info("[duo] fini : {}", results.get("verdict").getAsString());
        minecraft.stop();
    }

    @SubscribeEvent
    public static void onSystemChat(ClientChatReceivedEvent.System event) {
        if (ProbeConfig.duo()) {
            HEARD.add(event.getMessage().getString());
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (!ProbeConfig.duo() || event.phase != TickEvent.Phase.END || finished) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        // Les bulles du jeu (messages non vérifiables hors ligne, tutoriel) cacheraient le film.
        minecraft.getToasts().clear();
        if (flow == null) {
            if (!(minecraft.screen instanceof TitleScreen) || minecraft.getOverlay() != null || !MCEF.isInitialized()) {
                return;
            }
            flow = new DuoClientFlow(minecraft.getUser().getName());
        }
        try {
            if (minecraft.screen instanceof DisconnectedScreen) {
                throw new IllegalStateException("le serveur a coupé la connexion");
            }
            if (flow.tick(minecraft)) {
                flow.finish(minecraft, null);
            }
        } catch (Throwable t) {
            LOG.error("[duo] échec", t);
            flow.finish(minecraft, t.toString());
        }
    }
}
