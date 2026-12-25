package fr.eriniumgroup.roleplay.dev;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.systems.RenderSystem;
import fr.eriniumgroup.roleplay.character.CharacterConfig;
import fr.eriniumgroup.roleplay.character.CharacterFeature;
import fr.eriniumgroup.roleplay.character.appearance.Appearance;
import fr.eriniumgroup.roleplay.character.appearance.Catalog;
import fr.eriniumgroup.roleplay.character.appearance.SkinComposer;
import fr.eriniumgroup.roleplay.character.client.AppearanceTextures;
import fr.eriniumgroup.roleplay.character.client.CharacterScreen;
import fr.eriniumgroup.roleplay.character.client.PortraitPlayer;
import fr.eriniumgroup.roleplay.character.data.CharacterData;
import fr.eriniumgroup.roleplay.client.web.mcef.MCEF;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Random;
import java.util.function.BooleanSupplier;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;

/**
 * La création de personnage avec un vrai client ({@code -Derinium.probe=personnage}, lancement {@code runClientPersonnage}) :
 * un monde plat, le module forcé en marche, l'apparence choisie à la souris dans la page, l'identité tapée au clavier, la
 * carte, la vue à la troisième personne, la retouche par le staff et la remise à zéro. Verdict dans
 * {@code personnage.json}, images d'un film dans {@code screenshots/film}. N'écoute ni la souris ni le clavier de la
 * machine.
 */
@Mod.EventBusSubscriber(modid = "erinium_roleplay", value = Dist.CLIENT)
public final class CharacterFlow extends Scenario {
    private static final Logger LOG = LogManager.getLogger("erinium-personnage");
    private static final int MENU_LIMIT = 20 * 240;

    private static CharacterFlow flow;
    private static boolean finished;
    private static int menuTicks;

    private final JsonObject results = new JsonObject();
    private boolean failed;

    private CharacterFlow() {
        then(1, m -> {
            GLFW.glfwSetWindowSize(m.getWindow().getWindow(), 1280, 720);
            m.options.pauseOnLostFocus = false;
            m.getTutorial().setStep(TutorialSteps.NONE);
            m.options.guiScale().set(2);
            m.resizeDisplay();
            CharacterConfig.forceForTests(true);
            PageRegionFlow.createWorld(m);
        });
        when(40, m -> m.screen instanceof CharacterScreen, m -> {
            new File(m.gameDirectory, "screenshots/film").mkdirs();
            server(m, server -> {
                server.overworld().setDayTime(5500);
                server.overworld().getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DAYLIGHT)
                        .set(false, server);
                server.overworld().setWeatherParameters(20000, 0, false, false);
            });
        });
        then(60, m -> {
            check("création ouverte à l'arrivée", m.screen instanceof CharacterScreen);
            run(m, CURSEUR);
            filming = true;
        });

        // Apparence : une femme, puis le visage et les cheveux.
        pause(30);
        click(".pills button:nth-child(2)", 40);
        click(".swatches .swatch:nth-child(4)", 30);
        turnBy(60, 10);
        turnBy(20, 15);
        click(".tabs button:nth-child(2)", 40);
        check("visage présenté de face après avoir tourné", CharacterFlow::facing);
        click(".scroll .group:nth-child(1) .choice:nth-child(2)", 30);
        click(".scroll .group:nth-child(2) .swatch:nth-child(5)", 30);
        click(".scroll .group:nth-child(5) .choice:nth-child(2)", 30);
        click(".tabs button:nth-child(3)", 40);
        click(".scroll .group:nth-child(1) .choice:nth-child(3)", 30);
        click(".scroll .group:nth-child(1) .choice:nth-child(4)", 30);
        click(".scroll .group:nth-child(1) .choice:nth-child(5)", 30);
        click(".scroll .group:nth-child(2) .swatch:nth-child(8)", 30);
        turnBy(60, 10);
        capture("femme-coiffure");
        // Un homme barbu pour montrer la pilosité, puis retour au hasard.
        click(".tabs button:nth-child(1)", 20);
        click(".pills button:nth-child(1)", 30);
        click(".tabs button:nth-child(4)", 30);
        click(".scroll .group:nth-child(1) .choice:nth-child(2)", 40);
        capture("homme-barbe");
        click(".tabs button:nth-child(5)", 30);
        click(".scroll .group:nth-child(1) .pills button:nth-child(1)", 30);
        click(".actions button:nth-child(1)", 50);
        click(".actions button:nth-child(1)", 50);
        capture("au-hasard");
        click(".tabs button:nth-child(1)", 20);
        click(".pills button:nth-child(2)", 30);
        click(".actions button:nth-child(3)", 40);

        // Identité, tapée au clavier.
        field("first_name", "Inès");
        field("last_name", "Valmont");
        field("day", "08");
        field("month", "03");
        field("year", "1994");
        field("birth_place", "Saint-Étienne");
        pause(30);
        capture("identite");
        click("#submit", 80);
        then(20, m -> {
            check("page fermée après la création", m.screen == null);
            check("carte dans l'inventaire", cardSlot(m) >= 0);
            check("skin composé porté par le joueur",
                    "erinium_roleplay".equals(m.player.getSkinTextureLocation().getNamespace()));
        });
        check("personnage enregistré par le serveur", m -> record(m) != null
                && "Valmont".equals(record(m).identity().lastName()));

        // En jeu : de face puis de dos.
        then(10, m -> {
            server(m, server -> {
                ServerPlayer player = server.getPlayerList().getPlayers().get(0);
                player.teleportTo(server.overworld(), 0.5, -60, 0.5, 180, 8);
            });
            m.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        });
        pause(60);
        capture("en-jeu-face");
        closeUp("en-jeu-visage");
        then(1, m -> {
            RenderSystem.bindTexture(m.getTextureManager().getTexture(m.player.getSkinTextureLocation()).getId());
            check("mipmaps gardés après le rendu", GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D,
                    GL11.GL_TEXTURE_MIN_FILTER) == GL11.GL_LINEAR_MIPMAP_LINEAR);
            check("skin de près en haute définition, lissé",
                    GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH) == SkinComposer.SIZE
                            && GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER) == GL11.GL_LINEAR);
            PlayerModel<?> model = ((PlayerRenderer) m.getEntityRenderDispatcher()
                    .getRenderer(m.player)).getModel();
            check("seconde couche vide du skin masquée", !model.hat.visible && !model.jacket.visible
                    && !model.leftSleeve.visible && !model.rightSleeve.visible
                    && !model.leftPants.visible && !model.rightPants.visible);
            Appearance worn = record(m).appearance();
            ResourceLocation hair = AppearanceTextures.hair(m.player.getUUID(), worn.hair(), worn);
            if (hair != null) {
                RenderSystem.bindTexture(m.getTextureManager().getTexture(hair).getId());
            }
            check("coiffure de près en haute définition, lissée", hair != null
                    && GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH) == SkinComposer.HAIR_SIZE
                    && GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER) == GL11.GL_LINEAR);
        });
        then(10, m -> m.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        pause(50);
        capture("en-jeu-dos");
        then(10, m -> m.options.setCameraType(CameraType.FIRST_PERSON));

        // La carte en main, puis regardée.
        then(20, m -> m.player.getInventory().selected = cardSlot(m));
        then(40, m -> m.gameMode.useItem(m.player, InteractionHand.MAIN_HAND));
        then(50, m -> {
            check("carte affichée", m.screen instanceof CharacterScreen);
            run(m, CURSEUR);
        });
        pause(40);
        capture("carte");
        click(".veil button", 30);
        then(5, m -> check("carte refermée", m.screen == null));

        // D'autres habitants : des modèles posés par le banc pour montrer la variété (ils n'existent que chez ce client).
        then(10, CharacterFlow::crowd);
        then(10, m -> server(m, server -> server.getPlayerList().getPlayers().get(0)
                .teleportTo(server.overworld(), 0.5, -60, 0.5, 0, 6)));
        pause(120);
        capture("habitants");
        closeUp("habitants-visages");
        then(10, m -> server(m, server -> server.getPlayerList().getPlayers().get(0)
                .teleportTo(server.overworld(), 0.5, -60, 2.0, -18, 4)));
        pause(60);

        // Retouche par le staff, puis remise à zéro.
        then(10, m -> server(m, server -> {
            server.getPlayerList().op(server.getPlayerList().getPlayers().get(0).getGameProfile());
            command(server, "adminskin @p");
        }));
        when(30, m -> m.screen instanceof CharacterScreen, m -> run(m, CURSEUR));
        pause(20);
        click(".tabs button:nth-child(3)", 30);
        click(".scroll .group:nth-child(1) .choice:nth-child(2)", 30);
        click(".scroll .group:nth-child(2) .swatch:nth-child(6)", 30);
        capture("retouche");
        click(".actions button:nth-child(3)", 50);
        then(5, m -> check("retouche enregistrée, page fermée", m.screen == null));
        then(10, m -> m.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        pause(50);
        then(10, m -> m.options.setCameraType(CameraType.FIRST_PERSON));
        then(10, m -> server(m, server -> command(server, "wipe @p")));
        when(40, m -> m.screen instanceof CharacterScreen, m -> run(m, CURSEUR));
        then(40, m -> {
            check("création rouverte après /wipe", m.screen instanceof CharacterScreen);
            check("carte retirée", cardSlot(m) < 0);
        });
        capture("apres-wipe");
    }

    /** L'angle du personnage de l'éditeur est revenu à celui de présentation. */
    private static boolean facing(Minecraft minecraft) {
        try {
            Field turn = CharacterScreen.class.getDeclaredField("turn");
            turn.setAccessible(true);
            return turn.getFloat(minecraft.screen) == 20;
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    private static void command(net.minecraft.server.MinecraftServer server, String line) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), line);
    }

    private static fr.eriniumgroup.roleplay.character.data.CharacterRecord record(Minecraft minecraft) {
        return CharacterData.get(minecraft.getSingleplayerServer()).account(minecraft.player.getUUID()).active();
    }

    private static int cardSlot(Minecraft minecraft) {
        for (int slot = 0; slot < 9; slot++) {
            if (minecraft.player.getInventory().getItem(slot).is(CharacterFeature.IDENTITY_CARD.get())) {
                return slot;
            }
        }
        return -1;
    }

    /** Huit modèles d'apparences au hasard, en arc devant le joueur. */
    private static void crowd(Minecraft minecraft) {
        Random random = new Random(20261224);
        for (int i = 0; i < 8; i++) {
            String sex = Catalog.SEXES.get(i % 2);
            Appearance appearance = Catalog.get().random(sex, random);
            PortraitPlayer person = new PortraitPlayer(minecraft.level, appearance);
            double x = 0.5 + (i - 3.5) * 1.05;
            double z = 4.2 + Math.abs(i - 3.5) * 0.18;
            float yaw = 180 + (i - 3.5f) * 6;
            person.moveTo(x, -60, z, yaw, 0);
            person.yBodyRot = person.yBodyRotO = person.yHeadRot = person.yHeadRotO = yaw;
            minecraft.level.addPlayer(-100 - i, person);
            AppearanceTextures.skin(appearance);
        }
    }

    /** Une prise au champ serré : les visages tels qu'on les voit en jeu. */
    private void closeUp(String name) {
        then(1, m -> m.options.fov().set(30));
        pause(40);
        capture(name);
        then(1, m -> m.options.fov().set(70));
        pause(20);
    }

    private void pause(int ticks) {
        then(ticks, m -> {
        });
    }

    /** Fait tourner le personnage de l'éditeur, un peu à chaque tick. */
    private void turnBy(int ticks, int pixels) {
        for (int i = 0; i < ticks; i++) {
            then(1, m -> run(m, "window.cefQuery({request:JSON.stringify({a:'turn',dx:" + pixels
                    + "}),onSuccess:function(){},onFailure:function(){}})"));
        }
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

    private void check(String name, boolean ok) {
        results.addProperty(name, ok);
        failed |= !ok;
        LOG.info("[personnage] {} : {}", name, ok ? "oui" : "NON");
    }

    private void check(String name, java.util.function.Predicate<Minecraft> condition) {
        then(5, m -> m.getSingleplayerServer().execute(() -> {
            boolean ok = safe(() -> condition.test(m));
            m.execute(() -> check(name, ok));
        }));
    }

    private static boolean safe(BooleanSupplier condition) {
        try {
            return condition.getAsBoolean();
        } catch (RuntimeException e) {
            LOG.error("[personnage] vérification en échec", e);
            return false;
        }
    }

    private void finish(Minecraft minecraft, String failure) {
        finished = true;
        CharacterConfig.forceForTests(null);
        if (failure != null) {
            results.addProperty("echec", failure);
        }
        results.addProperty("verdict", failure == null && !failed ? "PASS" : "FAIL");
        try {
            Files.writeString(new File(minecraft.gameDirectory, "personnage.json").toPath(),
                    new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(results),
                    StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOG.error("[personnage] personnage.json non écrit", e);
        }
        LOG.info("[personnage] fini : {}", results.get("verdict").getAsString());
        minecraft.stop();
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (!ProbeConfig.character() || event.phase != TickEvent.Phase.END || finished) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (flow == null) {
            if (!(minecraft.screen instanceof TitleScreen) || minecraft.getOverlay() != null || !MCEF.isInitialized()) {
                if (++menuTicks > MENU_LIMIT) {
                    finished = true;
                    LOG.error("[personnage] menu titre jamais atteint");
                    minecraft.stop();
                }
                return;
            }
            flow = new CharacterFlow();
        }
        try {
            if (flow.tick(minecraft)) {
                flow.finish(minecraft, null);
            }
        } catch (Throwable t) {
            LOG.error("[personnage] échec", t);
            flow.finish(minecraft, t.toString());
        }
    }
}
