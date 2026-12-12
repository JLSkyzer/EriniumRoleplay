package fr.eriniumgroup.roleplay.dev;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import fr.eriniumgroup.roleplay.client.web.mcef.GuiFrameRate;
import fr.eriniumgroup.roleplay.client.web.mcef.MCEF;
import fr.eriniumgroup.roleplay.client.web.mcef.MCEFBrowser;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Banc de cadence des pages MCEF, developpement seulement (actif avec {@code -Derinium.probe=mcef-fps}).
 *
 * <p>Un client sans monde ni joueur ouvre deux navigateurs sur {@code raf.html} (une page qui repeint en continu), mesure
 * le nombre de peintures par seconde recues de Chromium pour chaque cadence demandee, puis ecrit {@code probe.json}
 * dans le dossier du jeu et arrete le jeu. Il ne touche ni a la souris ni au clavier.
 *
 * <p>Sequence : (0) page ouverte apres {@code setGuiFrameRate(60)} fait AVANT toute page, sans autre appel ; (1) passage a
 * 30 pendant que le second navigateur se ferme ; (2) retour a 60 ; (3) retour a 30. Chaque etape : 3 s de chauffe puis
 * 5 s de mesure, valeur = mediane des releves pris chaque seconde.
 *
 * <p>Mode 120 (le jeu demarre avec {@code gui-frame-rate=120}, voir {@code Lancer-Probe.ps1 -Cadence 120}) : creation a
 * 120 (lu dans la configuration), puis 60, 30, retour a 120 ; pas de film.
 */
@Mod.EventBusSubscriber(modid = "erinium_roleplay", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class McefProbe {
    private static final Logger LOG = LogManager.getLogger("erinium-probe");
    private static final String URL = "mod://erinium_roleplay/dev/raf.html";
    private static final long SECONDE = 1_000_000_000L;
    private static final long CHAUFFE = 3 * SECONDE;
    private static final int RELEVES = 5;
    private static final long ATTENTE_MCEF = 240 * SECONDE;
    private static final long LIMITE_ETAPE = 45 * SECONDE;

    /** Etapes : nom, cadence a demander (null = ne rien demander, c'est le cas « avant toute page »), cible attendue. */
    private record Etape(String nom, GuiFrameRate demande, int cible) {
    }

    private static final Etape[] ETAPES_60 = {
            new Etape("creation (60 posee avant toute page)", null, 60),
            new Etape("passage a 30 pendant la fermeture du second navigateur", GuiFrameRate.FPS_30, 30),
            new Etape("retour a 60", GuiFrameRate.FPS_60, 60),
            new Etape("retour a 30", GuiFrameRate.FPS_30, 30),
    };

    /** Mode 120 (jeu demarre avec gui-frame-rate=120 : pilotage externe des images, composition logicielle). */
    private static final Etape[] ETAPES_120 = {
            new Etape("creation (120 lu dans la configuration, avant toute page)", null, 120),
            new Etape("passage a 60 pendant la fermeture du second navigateur", GuiFrameRate.FPS_60, 60),
            new Etape("passage a 30", GuiFrameRate.FPS_30, 30),
            new Etape("retour a 120", GuiFrameRate.FPS_120, 120),
    };

    private static Etape[] etapes = ETAPES_60;
    private static boolean mode120;

    private enum Phase { ATTENTE_MCEF, CHAUFFE, MESURE, FILM_CHAUFFE, FILM_REGLAGE, FILM, FINI }

    private static Phase phase = Phase.ATTENTE_MCEF;
    private static long debutPhase;
    private static long debutEtape;
    private static boolean initialise;
    private static boolean premierePeinture;
    private static int etape;
    private static boolean nativeAvailable;
    private static MCEFBrowser premier;
    private static MCEFBrowser second;
    private static long images;
    private static long dernierReleve;
    private static final List<Double> peintures = new ArrayList<>();
    private static final List<Double> imagesJeu = new ArrayList<>();
    private static final JsonArray resultats = new JsonArray();

    // Film : deux pages cote a cote, l'une limitee a 30, l'autre a 60, prises a 60 images par seconde pendant 10 s.
    private static final int FILM_IMAGES = 600;
    private static MCEFBrowser filmA;
    private static MCEFBrowser filmB;
    private static File filmDossier;
    private static ExecutorService filmEcriture;
    private static int filmIndex;
    private static String filmErreur;

    private McefProbe() {
    }

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (!ProbeConfig.actif() || event.phase != TickEvent.Phase.END || phase == Phase.FINI) {
            return;
        }
        try {
            avancer(System.nanoTime());
        } catch (Throwable t) {
            terminer("echec : " + t, t);
        }
    }

    private static void avancer(long now) {
        if (!initialise) {
            initialise = true;
            debutPhase = now;
            Minecraft mc = Minecraft.getInstance();
            // Ni plafond, ni synchro verticale, ni pause : le banc mesure la page, pas le jeu.
            mc.options.enableVsync().set(false);
            mc.options.framerateLimit().set(260);
            mc.options.pauseOnLostFocus = false;
            LOG.info("[probe] demarre : fps du jeu libres, attente de MCEF");
        }
        images++;
        switch (phase) {
            case ATTENTE_MCEF -> {
                if (MCEF.isInitialized()) {
                    demarrer(now);
                } else if (now - debutPhase > ATTENTE_MCEF) {
                    terminer("MCEF non initialise apres " + (ATTENTE_MCEF / SECONDE) + " s", null);
                }
            }
            case CHAUFFE -> {
                // Premier demarrage de Chromium : la page met plusieurs secondes a apparaitre. L'etape 0 ne mesure la
                // cadence de creation qu'a partir de la premiere peinture, sinon elle mesure le demarrage de Chromium.
                if (etape == 0 && !premierePeinture) {
                    if (premier.getPaintsPerSecond() > 0) {
                        premierePeinture = true;
                        debutPhase = now;
                        LOG.info("[probe] premiere peinture de la page");
                    } else if (now - debutEtape > 30 * SECONDE) {
                        terminer("aucune peinture de la page 30 s apres sa creation", null);
                    }
                    return;
                }
                if (now - debutPhase >= CHAUFFE) {
                    phase = Phase.MESURE;
                    debutPhase = now;
                    dernierReleve = now;
                    images = 0;
                }
                verifierLimite(now);
            }
            case MESURE -> {
                if (now - dernierReleve >= SECONDE) {
                    double dt = (now - dernierReleve) / (double) SECONDE;
                    peintures.add(premier.getPaintsPerSecond());
                    imagesJeu.add(images / dt);
                    images = 0;
                    dernierReleve = now;
                    LOG.info("[probe] etape {} releve {} : {} peintures/s, jeu {} im/s", etape, peintures.size(),
                            peintures.get(peintures.size() - 1), imagesJeu.get(imagesJeu.size() - 1));
                    if (peintures.size() == RELEVES) {
                        cloreEtape();
                        if (etape + 1 < etapes.length) {
                            commencer(etape + 1, now);
                        } else if (mode120) {
                            // Le film est pris a 60 images par seconde : il ne montrerait pas le 120.
                            terminer(null, null);
                        } else {
                            commencerFilm(now);
                        }
                    }
                }
                verifierLimite(now);
            }
            case FILM_CHAUFFE -> {
                if (now - debutPhase >= 3 * SECONDE) {
                    // Le gestionnaire de creation a pose 60 sur les deux ; la premiere page repasse a 30, seule.
                    filmA.applyGuiFrameRate(GuiFrameRate.FPS_30);
                    phase = Phase.FILM_REGLAGE;
                    debutPhase = now;
                }
            }
            case FILM_REGLAGE -> {
                if (now - debutPhase >= 2 * SECONDE) {
                    phase = Phase.FILM;
                    debutPhase = now;
                    filmIndex = 0;
                    LOG.info("[probe] film : prise de {} images", FILM_IMAGES);
                }
            }
            case FILM -> filmer(now);
            default -> {
            }
        }
    }

    private static void commencerFilm(long now) {
        try {
            filmDossier = new File(Minecraft.getInstance().gameDirectory, "film/frames");
            if (filmDossier.exists()) {
                File[] anciens = filmDossier.listFiles();
                if (anciens != null) {
                    for (File f : anciens) {
                        f.delete();
                    }
                }
            }
            filmDossier.mkdirs();
            filmEcriture = Executors.newFixedThreadPool(2);
            // L'etape 3 a laisse la cadence globale a 30 : le film repart du choix 60, A est ramene a 30 explicitement.
            MCEF.setGuiFrameRate(GuiFrameRate.FPS_60);
            filmA = MCEF.createBrowser(URL, false, 512, 512);
            filmB = MCEF.createBrowser(URL, false, 512, 512);
            phase = Phase.FILM_CHAUFFE;
            debutPhase = now;
            debutEtape = now;
            LOG.info("[probe] film : deux navigateurs ouverts");
        } catch (Throwable t) {
            filmErreur = "film impossible : " + t;
            LOG.error("[probe] {}", filmErreur, t);
            terminer(null, null);
        }
    }

    private static void filmer(long now) {
        try {
            long attendu = debutPhase + filmIndex * SECONDE / 60;
            if (now >= attendu) {
                FilmCapture.Pixels a = FilmCapture.lire(filmA);
                FilmCapture.Pixels b = FilmCapture.lire(filmB);
                int index = filmIndex++;
                String legendeA = String.format(java.util.Locale.ROOT, "Limitee a 30 : %.0f peintures/s", filmA.getPaintsPerSecond());
                String legendeB = String.format(java.util.Locale.ROOT, "Limitee a 60 : %.0f peintures/s", filmB.getPaintsPerSecond());
                String temps = String.format(java.util.Locale.ROOT, "t = %.2f s", index / 60.0);
                File dossier = filmDossier;
                filmEcriture.execute(() -> FilmCapture.ecrire(dossier, index, a, b, legendeA, legendeB, temps));
            }
            if (filmIndex >= FILM_IMAGES) {
                finirFilm();
                terminer(null, null);
            } else if (now - debutPhase > 40 * SECONDE) {
                throw new IllegalStateException("prise du film trop lente (" + filmIndex + " images en 40 s)");
            }
        } catch (Throwable t) {
            filmErreur = "film interrompu : " + t;
            LOG.error("[probe] {}", filmErreur, t);
            finirFilm();
            terminer(null, null);
        }
    }

    private static void finirFilm() {
        try {
            if (filmEcriture != null) {
                filmEcriture.shutdown();
                if (!filmEcriture.awaitTermination(120, TimeUnit.SECONDS)) {
                    filmErreur = "ecriture des images du film trop lente";
                }
            }
            if (filmA != null) {
                filmA.close();
                filmA = null;
            }
            if (filmB != null) {
                filmB.close();
                filmB = null;
            }
        } catch (Throwable t) {
            filmErreur = "fin du film : " + t;
        }
    }

    private static void demarrer(long now) {
        mode120 = MCEF.getGuiFrameRate() == GuiFrameRate.FPS_120;
        if (mode120) {
            // Le 120 se decide au demarrage (configuration) : le banc verifie que CEF est bien en pilotage externe.
            etapes = ETAPES_120;
            if (!MCEF.isExternalFrames()) {
                terminer("gui-frame-rate=120 mais MCEF n'est pas en pilotage externe des images (natif ancien ?)", null);
                return;
            }
        } else {
            // Cas « avant toute page » : la cadence est posee alors qu'aucun navigateur n'existe.
            MCEF.setGuiFrameRate(GuiFrameRate.FPS_60);
        }
        premier = MCEF.createBrowser(URL, false, 512, 512);
        second = MCEF.createBrowser(URL, false, 512, 512);
        // -1 = le natif ne fournit pas la methode (natif d'origine de MCEF) ; tout autre nombre = disponible.
        nativeAvailable = premier.getWindowlessFrameRate() != -1;
        LOG.info("[probe] MCEF pret, deux navigateurs ouverts, natif a jour : {}", nativeAvailable);
        commencer(0, now);
    }

    private static void commencer(int i, long now) {
        etape = i;
        Etape e = etapes[i];
        if (e.demande() != null) {
            MCEF.setGuiFrameRate(e.demande());
            if (i == 1 && second != null) {
                // Cas « fermeture pendant le changement » : aucun plantage, le premier navigateur suit quand meme.
                second.close();
                second = null;
            }
        }
        peintures.clear();
        imagesJeu.clear();
        phase = Phase.CHAUFFE;
        debutPhase = now;
        debutEtape = now;
        LOG.info("[probe] etape {} : {} (cible {})", i, e.nom(), e.cible());
    }

    private static void cloreEtape() {
        Etape e = etapes[etape];
        double mesure = ProbeVerdict.median(peintures);
        double jeu = ProbeVerdict.median(imagesJeu);
        boolean limite = ProbeVerdict.limitedByGame(jeu, e.cible());
        JsonObject r = new JsonObject();
        r.addProperty("step", e.nom());
        r.addProperty("target", e.cible());
        r.addProperty("measured", mesure);
        r.addProperty("gameFps", jeu);
        r.addProperty("limitedByGame", limite);
        // Quand le jeu est trop lent pour conclure, ok n'est pas evalue (faux ici, a lire avec limitedByGame).
        r.addProperty("ok", !limite && ProbeVerdict.ok(mesure, e.cible()));
        r.add("samples", tableau(peintures));
        r.add("gameSamples", tableau(imagesJeu));
        resultats.add(r);
    }

    private static JsonArray tableau(List<Double> valeurs) {
        JsonArray a = new JsonArray();
        valeurs.forEach(a::add);
        return a;
    }

    private static void verifierLimite(long now) {
        if (phase != Phase.FILM && now - debutEtape > LIMITE_ETAPE) {
            terminer("etape " + etape + " bloquee depuis plus de " + (LIMITE_ETAPE / SECONDE) + " s", null);
        }
    }

    private static void terminer(String erreur, Throwable cause) {
        if (phase == Phase.FINI) {
            return;
        }
        phase = Phase.FINI;
        if (erreur != null) {
            LOG.error("[probe] {}", erreur, cause);
        }
        JsonObject json = new JsonObject();
        json.addProperty("nativeAvailable", nativeAvailable);
        json.addProperty("mode", mode120 ? "120" : "60");
        json.addProperty("externalFrames", MCEF.isExternalFrames());
        json.add("results", resultats);
        json.addProperty("filmFrames", filmIndex);
        json.addProperty("filmError", filmErreur);
        if (erreur == null) {
            json.add("error", null);
        } else {
            json.addProperty("error", erreur);
            ecrirePileDesFils();
        }
        try {
            if (premier != null) {
                premier.close();
            }
            if (second != null) {
                second.close();
            }
        } catch (RuntimeException e) {
            LOG.warn("[probe] fermeture des navigateurs : {}", e.toString());
        }
        ecrire("probe.json", new GsonBuilder().setPrettyPrinting().serializeNulls().create().toJson(json));
        LOG.info("[probe] termine, arret du jeu");
        Minecraft.getInstance().stop();
    }

    private static void ecrirePileDesFils() {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<Thread, StackTraceElement[]> e : Thread.getAllStackTraces().entrySet()) {
            sb.append("\"").append(e.getKey().getName()).append("\" ").append(e.getKey().getState()).append('\n');
            for (StackTraceElement el : e.getValue()) {
                sb.append("    at ").append(el).append('\n');
            }
            sb.append('\n');
        }
        ecrire("probe-threads.txt", sb.toString());
    }

    private static void ecrire(String nom, String texte) {
        Path dossier = Minecraft.getInstance().gameDirectory.toPath();
        Path tmp = dossier.resolve(nom + ".tmp");
        try {
            Files.writeString(tmp, texte, StandardCharsets.UTF_8);
            Files.move(tmp, dossier.resolve(nom), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            LOG.error("[probe] ecriture de {} impossible", nom, e);
        }
    }
}
