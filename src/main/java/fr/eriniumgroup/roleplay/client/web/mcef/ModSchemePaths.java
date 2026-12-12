package fr.eriniumgroup.roleplay.client.web.mcef;

import java.util.Locale;

/** Chemins de ressources du schéma {@code mod://} (logique pure, sans classe de Minecraft ni de CEF). */
final class ModSchemePaths {
    private ModSchemePaths() {
    }

    /** Chemin de ressource sans barre initiale : un ClassLoader renvoie null pour « /assets/... ». */
    static String resourcePath(String mod, String loc) {
        return "assets/" + mod.toLowerCase(Locale.US) + "/html/" + loc.toLowerCase(Locale.US);
    }
}
