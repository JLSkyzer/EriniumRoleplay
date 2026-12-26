package fr.eriniumgroup.roleplay.character.clothing;

import net.minecraftforge.common.ForgeConfigSpec;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;

/** La configuration des vêtements : {@code config/erinium_roleplay-clothing.toml}, lue à un seul endroit. */
public final class ClothingConfig {

    /** La tenue de départ par défaut, la même pour les deux sexes. */
    public static final List<String> DEFAULT_START =
            List.of("haut/tshirt_poche#0", "pantalon/jean_droit#0", "chaussures/baskets_toile#0");

    public static final ForgeConfigSpec SPEC;

    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> START_MALE;
    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> START_FEMALE;

    /** Réservé aux essais. */
    @Nullable
    private static volatile Map<String, List<String>> forced;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.comment("Tenue portée par un nouveau personnage, par sexe : des entrées \"emplacement/piece#coloris\"",
                "(le coloris est son indice, 0 pour l'original). Une liste vide n'habille personne.").push("start");
        START_MALE = builder.defineList("male", DEFAULT_START, entry -> entry instanceof String);
        START_FEMALE = builder.defineList("female", DEFAULT_START, entry -> entry instanceof String);
        builder.pop();
        SPEC = builder.build();
    }

    private ClothingConfig() {
    }

    /** La tenue de départ d'un sexe ({@code m} ou {@code f}). */
    public static List<String> startingOutfit(String sex) {
        Map<String, List<String>> override = forced;
        if (override != null) {
            return override.getOrDefault(sex, List.of());
        }
        return List.copyOf("f".equals(sex) ? START_FEMALE.get() : START_MALE.get());
    }

    /** Essais seulement : {@code null} rend la décision à la configuration. */
    public static void forceForTests(@Nullable Map<String, List<String>> outfits) {
        forced = outfits;
    }
}
