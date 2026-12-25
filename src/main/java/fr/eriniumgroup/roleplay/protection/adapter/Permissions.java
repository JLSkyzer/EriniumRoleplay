package fr.eriniumgroup.roleplay.protection.adapter;

/**
 * Qui a quels droits sur les régions quand aucun rang ne le dit : tous les droits de WorldGuard, contournement des
 * protections compris, vont aux opérateurs de niveau 2. Les rangs passent devant (voir core.rights.Rights).
 */
public final class Permissions {

    public static final int ADMIN_LEVEL = 2;

    private Permissions() {
    }

    public static boolean has(int permissionLevel, String node) {
        return node.startsWith("worldguard.") && permissionLevel >= ADMIN_LEVEL;
    }
}
