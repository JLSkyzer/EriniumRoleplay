package fr.eriniumgroup.roleplay.protection.platform;

import com.sk89q.util.yaml.YAMLFormat;
import com.sk89q.util.yaml.YAMLProcessor;
import com.sk89q.worldedit.util.report.Unreported;
import com.sk89q.worldguard.config.YamlWorldConfiguration;
import fr.eriniumgroup.roleplay.core.Reference;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;

/**
 * Configuration d'un monde : les cles {@code regions.*} de WorldGuard, avec les memes noms et les memes valeurs par
 * defaut. Le reste de la configuration du plugin (regles de monde hors regions) n'est pas repris.
 */
public final class ForgeWorldConfiguration extends YamlWorldConfiguration {

    @Unreported
    private final String worldKey;

    public boolean blockEntityPaintingDestroy;
    public boolean blockEntityItemFrameDestroy;
    public boolean blockEntityArmorStandDestroy;
    public boolean disableCreatureTurtleEggTrampling;
    public boolean disablePlayerTurtleEggTrampling;

    public ForgeWorldConfiguration(String worldKey, File folder, YAMLProcessor parentConfig) {
        this.worldKey = worldKey;
        this.parentConfig = parentConfig;
        File file = new File(folder, "config.yml");
        createIfMissing(file);
        this.config = new YAMLProcessor(file, true, YAMLFormat.EXTENDED);
        loadConfiguration();
    }

    static void createIfMissing(File file) {
        try {
            File parent = file.getParentFile();
            if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
                throw new IOException("impossible de creer " + parent);
            }
            if (!file.exists() && !file.createNewFile()) {
                throw new IOException("impossible de creer " + file);
            }
        } catch (IOException e) {
            Reference.LOGGER.error("Protection : configuration {} inaccessible", file, e);
        }
    }

    @Override
    public void loadConfiguration() {
        try {
            config.load();
        } catch (IOException e) {
            Reference.LOGGER.error("Protection : configuration du monde {} illisible", worldKey, e);
        }

        useRegions = getBoolean("regions.enable", true);
        regionInvinciblityRemovesMobs = getBoolean("regions.invincibility-removes-mobs", false);
        disableHealthRegain = getBoolean("default.disable-health-regain", false);
        regionCancelEmptyChatEvents = getBoolean("regions.cancel-chat-without-recipients", true);
        regionNetherPortalProtection = getBoolean("regions.nether-portal-protection", true);
        forceDefaultTitleTimes = config.getBoolean("regions.titles-always-use-default-times", true);
        useMaxPriorityAssociation = getBoolean("protection.use-max-priority-association", false);
        // Faux par defaut, contrairement au plugin : une machine d'un mod ne doit pas traverser les protections.
        fakePlayerBuildOverride = getBoolean("regions.fake-player-build-override", false);
        explosionFlagCancellation = getBoolean("regions.explosion-flags-block-entity-damage", true);
        // Vrais par défaut, contrairement au plugin : sans eux, water-flow ne fait rien et l'eau ou la lave venues de
        // dehors entrent dans une région.
        highFreqFlags = getBoolean("regions.high-frequency-flags", true);
        checkLiquidFlow = getBoolean("regions.protect-against-liquid-flow", true);
        regionWand = getString("regions.wand", "minecraft:leather");
        maxClaimVolume = getInt("regions.max-claim-volume", 30000);
        claimOnlyInsideExistingRegions = getBoolean("regions.claim-only-inside-existing-regions", false);
        setParentOnClaim = getString("regions.set-parent-on-claim", "");
        boundedLocationFlags = getBoolean("regions.location-flags-only-inside-regions", false);
        blockEntityPaintingDestroy = getBoolean("mobs.block-painting-destroy", false);
        blockEntityItemFrameDestroy = getBoolean("mobs.block-item-frame-destroy", false);
        blockEntityArmorStandDestroy = getBoolean("mobs.block-armor-stand-destroy", false);
        disableCreatureTurtleEggTrampling = getBoolean("turtle-egg.disable-creature-trampling", false);
        disablePlayerTurtleEggTrampling = getBoolean("turtle-egg.disable-player-trampling", false);

        maxRegionCountPerPlayer = getInt("regions.max-region-count-per-player.default", 7);
        maxRegionCounts = new HashMap<>();
        maxRegionCounts.put(null, maxRegionCountPerPlayer);
        for (String key : getKeys("regions.max-region-count-per-player")) {
            if (!key.equalsIgnoreCase("default")
                    && getProperty("regions.max-region-count-per-player." + key) instanceof Number number) {
                maxRegionCounts.put(key, number.intValue());
            }
        }
    }
}
