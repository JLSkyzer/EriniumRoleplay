package fr.eriniumgroup.roleplay.dev;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.eriniumgroup.mcef.client.MCEF;
import fr.eriniumgroup.mcef.client.web.WebScreen;
import fr.eriniumgroup.roleplay.client.web.RoleplayPages;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.glfw.GLFW;

/**
 * Preuve du pont entre une page et le jeu ({@code -Derinium.probe=page}, lancement {@code runClientPage}) : aller-retour,
 * saisie avec accents et AltGr, Retour arrière et Entrée, Échap, page étrangère refusée, message quand Chromium n'est pas prêt. Sans monde ;
 * écrit {@code page.json}, deux captures, puis ferme le jeu. N'écoute ni la souris ni le clavier de la machine.
 */
@Mod.EventBusSubscriber(modid = "erinium_roleplay", value = Dist.CLIENT)
public final class PageProbe {
    private static final Logger LOG = LogManager.getLogger("erinium-page");
    private static final String PAGE = "essai/pont.html";
    /** Une page qui n'est pas du mod et qui tente de parler au jeu. */
    private static final String ETRANGERE = "data:text/html,<script>window.cefQuery&&window.cefQuery("
            + "{request:'intrus',onFailure:function(){}})</script>";
    private static final String SAISIE = "é à è ç @ # €";
    private static final int LIMITE_ETAPE = 20 * 60;
    private static final int LIMITE_MCEF = 20 * 240;

    private enum Etape { MENU, PRET, PING, CLIC, SAISIE, RETOUR, CAPTURE, ECHAP, ETRANGERE, SANS_MCEF, MONDE, FINI }

    private static Etape etape = Etape.MENU;
    private static int ticks;
    private static final List<String> recues = new ArrayList<>();
    private static final JsonObject resultats = new JsonObject();
    private static WebScreen ecran;
    private static boolean ferme;
    private static boolean detournee;
    private static PageRegionFlow monde;

    private PageProbe() {
    }

    private static final WebScreen.Listener ECOUTEUR = new WebScreen.Listener() {
        @Override
        public void onRequest(String request) {
            recues.add(request);
        }

        @Override
        public void onClosed() {
            ferme = true;
        }
    };

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (!ProbeConfig.page() || event.phase != TickEvent.Phase.END || etape == Etape.FINI) {
            return;
        }
        try {
            avancer(Minecraft.getInstance());
        } catch (Throwable t) {
            LOG.error("[page] echec a l'etape {}", etape, t);
            resultats.addProperty("echec", etape + " : " + t);
            terminer(Minecraft.getInstance());
        }
    }

    private static void avancer(Minecraft minecraft) {
        if (etape == Etape.MONDE) {
            if (monde.tick(minecraft)) {
                terminer(minecraft);
            }
            return;
        }
        ticks++;
        int limite = etape == Etape.MENU ? LIMITE_MCEF : LIMITE_ETAPE;
        if (ticks > limite) {
            throw new IllegalStateException("etape trop longue, demandes recues : " + recues);
        }
        switch (etape) {
            case MENU -> {
                if (minecraft.screen instanceof TitleScreen && minecraft.getOverlay() == null && MCEF.isInitialized()) {
                    minecraft.options.pauseOnLostFocus = false;
                    ecran = ouvrir(minecraft, page("essai"));
                    passer(Etape.PRET);
                }
            }
            case PRET -> {
                if (recu("a") != null) {
                    ecran.push("{\"ping\":42}");
                    passer(Etape.PING);
                }
            }
            case PING -> {
                JsonObject retour = recu("recu");
                if (retour != null) {
                    noter("aller-retour", retour.getAsJsonObject("recu").get("ping").getAsInt() == 42);
                    passer(Etape.CLIC);
                }
            }
            case CLIC -> {
                // Le temps que la page soit peinte à sa taille avant de cliquer dedans.
                if (ticks == 20) {
                    cliquer(minecraft, 340, 65);
                    passer(Etape.SAISIE);
                }
            }
            case SAISIE -> {
                if (ticks == 10) {
                    // Un caractère de trop, que Retour arrière doit ôter.
                    for (char c : (SAISIE + "x").toCharArray()) {
                        ecrire(c);
                    }
                } else if (ticks == 15) {
                    taper(GLFW.GLFW_KEY_BACKSPACE);
                } else if (ticks == 20) {
                    taper(GLFW.GLFW_KEY_ENTER);
                } else if (ticks == 30) {
                    cliquer(minecraft, 140, 145);
                    passer(Etape.RETOUR);
                }
            }
            case RETOUR -> {
                JsonObject retour = recu("saisie");
                if (retour != null) {
                    String saisie = retour.get("saisie").getAsString();
                    resultats.addProperty("saisie", saisie);
                    noter("saisie identique", SAISIE.equals(saisie));
                    JsonObject entree = recu("entree");
                    noter("entree et retour arriere", entree != null && SAISIE.equals(entree.get("entree").getAsString()));
                    passer(Etape.CAPTURE);
                }
            }
            case CAPTURE -> {
                if (ticks == 20) {
                    capturer(minecraft, "pont");
                } else if (ticks >= 30) {
                    passer(Etape.ECHAP);
                }
            }
            case ECHAP -> {
                ecran.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0);
                noter("echap ferme", minecraft.screen != ecran && ferme);
                recues.clear();
                ecran = ouvrir(minecraft, page("etrangere"));
                passer(Etape.ETRANGERE);
            }
            case ETRANGERE -> {
                // La page du mod s'annonce d'abord ; son navigateur est ensuite envoye ailleurs.
                if (!detournee) {
                    if (recu("a") != null) {
                        recues.clear();
                        ecran.browser().loadURL(ETRANGERE);
                        detournee = true;
                        passer(Etape.ETRANGERE);
                    }
                } else if (ticks >= 100) {
                    // Sans ce premier controle, le second reussirait aussi si la page n'avait jamais ete chargee.
                    noter("page etrangere chargee", ecran.browser().getURL().startsWith("data:"));
                    noter("page etrangere refusee", !recues.contains("intrus"));
                    minecraft.screen.onClose();
                    ouvrir(minecraft, new WebScreen(RoleplayPages.PAGES, Component.literal("sans-mcef"), PAGE, ECOUTEUR) {
                        @Override
                        protected boolean pagesReady() {
                            return false;
                        }
                    });
                    passer(Etape.SANS_MCEF);
                }
            }
            case SANS_MCEF -> {
                if (ticks == 20) {
                    capturer(minecraft, "sans-mcef");
                } else if (ticks >= 30) {
                    Screen avant = minecraft.screen;
                    avant.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0);
                    noter("sans MCEF : echap ferme", minecraft.screen != avant);
                    monde = new PageRegionFlow();
                    passer(Etape.MONDE);
                }
            }
            default -> {
            }
        }
    }

    private static WebScreen page(String titre) {
        return new WebScreen(RoleplayPages.PAGES, Component.literal(titre), PAGE, ECOUTEUR);
    }

    private static WebScreen ouvrir(Minecraft minecraft, WebScreen screen) {
        minecraft.setScreen(screen);
        return screen;
    }

    private static void passer(Etape suivante) {
        etape = suivante;
        ticks = 0;
    }

    /** La première demande reçue qui porte ce champ, ou null. */
    private static JsonObject recu(String champ) {
        for (String demande : recues) {
            JsonObject objet = JsonParser.parseString(demande).getAsJsonObject();
            if (objet.has(champ)) {
                recues.remove(demande);
                return objet;
            }
        }
        return null;
    }

    /**
     * Un caractère comme le donne un clavier AZERTY sous Windows : avec AltGr, le jeu reçoit d'abord Ctrl gauche,
     * Alt droite et la touche (nommée d'après le clavier américain), puis le caractère composé.
     */
    private static void ecrire(char c) {
        int touche = c == '@' ? GLFW.GLFW_KEY_0 : c == '#' ? GLFW.GLFW_KEY_3 : c == '€' ? GLFW.GLFW_KEY_E : 0;
        if (touche == 0) {
            ecran.charTyped(c, 0);
            return;
        }
        int altGr = GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_ALT;
        appuyer(GLFW.GLFW_KEY_LEFT_CONTROL, GLFW.GLFW_MOD_CONTROL);
        appuyer(GLFW.GLFW_KEY_RIGHT_ALT, altGr);
        appuyer(touche, altGr);
        ecran.charTyped(c, altGr);
        relacher(touche, altGr);
        relacher(GLFW.GLFW_KEY_RIGHT_ALT, GLFW.GLFW_MOD_CONTROL);
        relacher(GLFW.GLFW_KEY_LEFT_CONTROL, 0);
    }

    private static void appuyer(int touche, int modificateurs) {
        ecran.keyPressed(touche, GLFW.glfwGetKeyScancode(touche), modificateurs);
    }

    private static void relacher(int touche, int modificateurs) {
        ecran.keyReleased(touche, GLFW.glfwGetKeyScancode(touche), modificateurs);
    }

    private static void taper(int touche) {
        int code = GLFW.glfwGetKeyScancode(touche);
        ecran.keyPressed(touche, code, 0);
        ecran.keyReleased(touche, code, 0);
    }

    /** Clic aux pixels de la page, par les méthodes de l'écran (le vrai clavier et la vraie souris sont coupés). */
    private static void cliquer(Minecraft minecraft, int x, int y) {
        double echelle = minecraft.getWindow().getGuiScale();
        ecran.mouseMoved(x / echelle, y / echelle);
        ecran.mouseClicked(x / echelle, y / echelle, 0);
        ecran.mouseReleased(x / echelle, y / echelle, 0);
    }

    static synchronized void noter(String nom, boolean ok) {
        resultats.addProperty(nom, ok);
        LOG.info("[page] {} : {}", nom, ok);
    }

    static void capturer(Minecraft minecraft, String nom) {
        Screenshot.grab(minecraft.gameDirectory, nom + ".png", minecraft.getMainRenderTarget(),
                message -> LOG.info("[page] capture {}", nom));
    }

    private static void terminer(Minecraft minecraft) {
        etape = Etape.FINI;
        try {
            Files.writeString(new File(minecraft.gameDirectory, "page.json").toPath(),
                    new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(resultats),
                    StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOG.error("[page] page.json non ecrit", e);
        }
        LOG.info("[page] fini");
        minecraft.stop();
    }
}
