package fr.eriniumgroup.roleplay.client.web;

import fr.eriniumgroup.roleplay.client.web.mcef.MCEF;
import fr.eriniumgroup.roleplay.client.web.mcef.MCEFBrowser;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import org.cef.browser.CefMessageRouter;
import org.cef.callback.CefQueryCallback;
import org.cef.handler.CefMessageRouterHandlerAdapter;

/**
 * Le chemin d'une page vers le jeu : {@code window.cefQuery({request: "..."})}. La réponse est immédiate et vide ;
 * ce que le jeu a à dire à la page passe par {@link WebScreen#push}.
 */
public final class WebBridge {
    private static final Logger LOG = LogManager.getLogger("erinium-web");
    private static final Map<CefBrowser, Consumer<String>> LISTENERS = new ConcurrentHashMap<>();
    private static CefMessageRouter router;

    private WebBridge() {
    }

    /**
     * À appeler <em>avant</em> de créer le navigateur : java-cef transmet les routeurs connus du client au moment de la
     * création.
     */
    public static void install() {
        if (router == null) {
            router = CefMessageRouter.create(new Handler());
            MCEF.getClient().getHandle().addMessageRouter(router);
        }
    }

    /** Les demandes de ce navigateur sont données à {@code listener}, sur le fil du client. */
    public static void attach(MCEFBrowser browser, Consumer<String> listener) {
        LISTENERS.put(browser, listener);
    }

    public static void detach(MCEFBrowser browser) {
        LISTENERS.remove(browser);
    }

    private static final class Handler extends CefMessageRouterHandlerAdapter {
        @Override
        public boolean onQuery(CefBrowser browser, CefFrame frame, long queryId, String request, boolean persistent,
                               CefQueryCallback callback) {
            if (frame == null || !WebPages.isModPage(frame.getURL())) {
                LOG.warn("Demande refusée : elle ne vient pas d'une page du mod");
                callback.failure(403, "page refusée");
                return true;
            }
            // tell et non execute : execute joue la tâche sur place quand on est déjà sur le fil du client, donc
            // dans ce rappel de CEF. Une page qui se ferme elle-même (« fermer », « voir en jeu ») fermerait alors
            // son navigateur à l'intérieur de son propre rappel, ce qui arrête la JVM sous MCEF 2.1.6 (note BDC).
            Minecraft.getInstance().tell(() -> {
                Consumer<String> listener = LISTENERS.get(browser);
                if (listener != null) {
                    listener.accept(request);
                }
            });
            callback.success("");
            return true;
        }
    }
}
