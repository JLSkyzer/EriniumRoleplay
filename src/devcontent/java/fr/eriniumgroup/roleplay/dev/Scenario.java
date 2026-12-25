package fr.eriniumgroup.roleplay.dev;

import com.mojang.blaze3d.platform.InputConstants;
import fr.eriniumgroup.roleplay.client.web.WebScreen;
import fr.eriniumgroup.roleplay.client.web.mcef.MCEFBrowser;
import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.Queue;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.server.MinecraftServer;
import org.lwjgl.glfw.GLFW;

/**
 * Un parcours de banc joué dans le jeu : des étapes à la suite (attendre, puis agir), les clics sur la page ouverte et
 * les images d'un film ({@code screenshots/film}, une image tous les deux ticks). Le curseur jaune est posé par l'essai
 * pour que le film montre où l'on clique.
 */
abstract class Scenario {

    static final String CURSEUR = "window.__demo=window.__demo||function(sel){var e=document.querySelector(sel);"
            + "if(!e){return;}e.scrollIntoView({block:'nearest'});var r=e.getBoundingClientRect();"
            + "var d=document.getElementById('__curseur');if(!d){d=document.body.appendChild(document.createElement('div'));"
            + "d.id='__curseur';d.style.cssText='position:fixed;width:22px;height:22px;margin:-11px;border-radius:50%;"
            + "background:rgba(255,216,61,.7);border:2px solid #13252e;z-index:99;pointer-events:none;left:50%;top:50%;"
            + "transition:left .4s,top .4s';}d.style.left=(r.left+r.width/2)+'px';d.style.top=(r.top+r.height/2)+'px';"
            + "setTimeout(function(){if(e.tagName==='INPUT'){e.focus();}else{e.click();}},450);};";

    private record Step(int delay, Predicate<Minecraft> ready, Consumer<Minecraft> action) {
    }

    private final Queue<Step> steps = new ArrayDeque<>();
    private int ticks;
    private int waited;
    private int frame;
    boolean filming;

    /** Vrai quand tout est joué. */
    boolean tick(Minecraft minecraft) {
        if (filming && minecraft.getOverlay() == null && ++ticks % 2 == 0) {
            Screenshot.grab(minecraft.gameDirectory, "film/" + frameName(frame++) + ".png",
                    minecraft.getMainRenderTarget(), message -> {
                    });
        }
        Step step = steps.peek();
        if (step == null) {
            return true;
        }
        if (!step.ready().test(minecraft)) {
            if (++waited > patience()) {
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

    /** Nom d'une image du film, sans son extension. */
    String frameName(int frame) {
        return String.format("f%05d", frame);
    }

    /** Ticks qu'une étape attend sa condition avant d'abandonner. */
    int patience() {
        return 20 * 120;
    }

    /* ---- Écriture du scénario ---- */

    void when(int wait, Predicate<Minecraft> ready, Consumer<Minecraft> action) {
        steps.add(new Step(wait, ready, action));
    }

    void then(int wait, Consumer<Minecraft> action) {
        when(wait, m -> true, action);
    }

    void click(String selector, int after) {
        then(5, m -> run(m, "window.__demo('" + selector.replace("'", "\\'") + "')"));
        then(after, m -> {
        });
    }

    /* ---- Jeu ---- */

    static void server(Minecraft minecraft, Consumer<MinecraftServer> action) {
        MinecraftServer server = minecraft.getSingleplayerServer();
        server.execute(() -> action.accept(server));
    }

    static void pressF6() {
        KeyMapping.click(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_F6));
    }

    static void run(Minecraft minecraft, String script) {
        try {
            Field field = WebScreen.class.getDeclaredField("browser");
            field.setAccessible(true);
            MCEFBrowser browser = (MCEFBrowser) field.get(minecraft.screen);
            browser.executeJavaScript(script, browser.getURL(), 0);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
