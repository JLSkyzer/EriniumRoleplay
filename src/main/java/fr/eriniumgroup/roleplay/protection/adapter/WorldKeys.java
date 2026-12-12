package fr.eriniumgroup.roleplay.protection.adapter;

/**
 * Cle sous laquelle les regions d'un monde sont rangees (dossier de {@code regions.yml}, argument {@code -w} de
 * {@code /rg}). WorldEdit Forge donne le meme nom (celui de la sauvegarde) a toutes les dimensions.
 */
public final class WorldKeys {

    private static final String OVERWORLD = "minecraft:overworld";

    private WorldKeys() {
    }

    public static String of(String levelName, String dimensionId) {
        if (OVERWORLD.equals(dimensionId)) {
            return levelName;
        }
        return levelName + "_" + dimensionId.replace(':', '_').replace('/', '_');
    }
}
