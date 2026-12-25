package fr.eriniumgroup.roleplay.core.rights;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * La forme d'un nœud de permission : {@code segment.segment}, en {@code [a-z0-9_]}. Le mod de rangs refuse tout le
 * reste, or les nœuds de WorldGuard finissent par des noms de région ou de monde qui peuvent contenir autre chose.
 * Conséquence : deux régions {@code a-b} et {@code a_b} partagent le même nœud.
 */
public final class Nodes {

    private static final Pattern REFUSED = Pattern.compile("[^a-z0-9_.]");
    private static final Pattern DOTS = Pattern.compile("\\.{2,}");
    private static final Pattern EDGE_DOTS = Pattern.compile("^\\.|\\.$");

    private Nodes() {
    }

    public static String safe(String raw) {
        String node = REFUSED.matcher(raw.toLowerCase(Locale.ROOT)).replaceAll("_");
        node = EDGE_DOTS.matcher(DOTS.matcher(node).replaceAll(".")).replaceAll("");
        return node.isEmpty() ? "_" : node;
    }
}
