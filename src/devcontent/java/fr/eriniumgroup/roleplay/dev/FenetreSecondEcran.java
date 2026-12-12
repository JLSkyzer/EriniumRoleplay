package fr.eriniumgroup.roleplay.dev;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.PointerBuffer;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWNativeWin32;
import org.lwjgl.system.Platform;
import org.lwjgl.system.windows.User32;

/**
 * Developpement seulement. Place la fenetre du banc sur un ecran autre que l'ecran principal (s'il y en a un) et la
 * montre sans focus ni activation, derriere les autres fenetres : Killian travaille pendant les essais.
 */
public final class FenetreSecondEcran {
    private static final Logger LOG = LogManager.getLogger("erinium-fenetre");
    /** Marge depuis le coin de la zone de travail, pour garder la barre de titre visible. */
    private static final int MARGE = 40;

    private FenetreSecondEcran() {
    }

    /** Fin de la creation de la fenetre (fil principal, GLFW l'exige). */
    public static void montrer(long handle) {
        deplacer(handle);
        GLFW.glfwSetWindowAttrib(handle, GLFW.GLFW_FOCUS_ON_SHOW, GLFW.GLFW_FALSE);
        long hwnd = Platform.get() == Platform.WINDOWS ? GLFWNativeWin32.glfwGetWin32Window(handle) : 0L;
        if (hwnd != 0L) {
            long style = User32.GetWindowLongPtr(hwnd, User32.GWL_EXSTYLE);
            User32.SetWindowLongPtr(hwnd, User32.GWL_EXSTYLE, style | User32.WS_EX_NOACTIVATE);
        }
        GLFW.glfwShowWindow(handle);
        if (hwnd != 0L) {
            User32.SetWindowPos(hwnd, User32.HWND_BOTTOM, 0, 0, 0, 0,
                    User32.SWP_NOMOVE | User32.SWP_NOSIZE | User32.SWP_NOACTIVATE);
        }
        LOG.info("[fenetre] montree sans le focus, derriere les autres (focus : {})",
                GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_FOCUSED) == GLFW.GLFW_TRUE);
    }

    private static void deplacer(long handle) {
        if (GLFW.glfwGetWindowMonitor(handle) != 0L) {
            LOG.info("[fenetre] non deplacee (plein ecran)");
            return;
        }
        PointerBuffer ecrans = GLFW.glfwGetMonitors();
        long principal = GLFW.glfwGetPrimaryMonitor();
        long autre = 0L;
        if (ecrans != null) {
            for (int i = 0; i < ecrans.limit(); i++) {
                if (ecrans.get(i) != principal) {
                    autre = ecrans.get(i);
                    break;
                }
            }
        }
        if (autre == 0L) {
            LOG.info("[fenetre] un seul ecran : la fenetre reste ou elle est, sans focus");
            return;
        }
        int[] x = new int[1];
        int[] y = new int[1];
        int[] l = new int[1];
        int[] h = new int[1];
        GLFW.glfwGetMonitorWorkarea(autre, x, y, l, h);
        GLFW.glfwSetWindowPos(handle, x[0] + MARGE, y[0] + MARGE);
        LOG.info("[fenetre] second ecran ({}, {})", x[0] + MARGE, y[0] + MARGE);
    }
}
