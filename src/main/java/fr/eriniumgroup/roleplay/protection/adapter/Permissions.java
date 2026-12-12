package fr.eriniumgroup.roleplay.protection.adapter;

/**
 * Qui a quels droits sur les regions. Le mod n'a pas encore de rangs : tous les droits de WorldGuard, contournement
 * des protections compris, vont aux operateurs de niveau 2.
 */
public final class Permissions {

    public static final int ADMIN_LEVEL = 2;

    private Permissions() {
    }

    public static boolean has(int permissionLevel, String node) {
        return node.startsWith("worldguard.") && permissionLevel >= ADMIN_LEVEL;
    }
}
