package fr.eriniumgroup.roleplay.core;

import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

/**
 * Constantes partagees du mod. Aucune dependance vers une fonctionnalite : tout le monde peut importer cette classe.
 */
public final class Reference {
    /** Doit correspondre a {@code mod_id} dans gradle.properties. */
    public static final String MOD_ID = "erinium_roleplay";

    public static final Logger LOGGER = LogUtils.getLogger();

    private Reference() {
    }

    /** Identifiant namespace du mod : {@code erinium_roleplay:<path>}. */
    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
