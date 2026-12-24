package fr.eriniumgroup.roleplay.character;

import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.loading.FMLEnvironment;

import javax.annotation.Nullable;

/** La configuration des personnages : {@code config/erinium_roleplay-character.toml}, lue à un seul endroit. */
public final class CharacterConfig {

    public enum Mode {
        /** Actif sur un serveur dédié ou un jeu installé, inactif dans l'environnement de développement. */
        AUTO,
        ON,
        OFF
    }

    public static final ForgeConfigSpec SPEC;

    private static final ForgeConfigSpec.EnumValue<Mode> MODE;

    /** Réservé aux essais. */
    @Nullable
    private static volatile Boolean forced;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.push("character");
        MODE = builder.comment("AUTO : création de personnage sur un serveur dédié ou un jeu installé. ON : toujours. OFF : jamais.")
                .defineEnum("mode", Mode.AUTO);
        builder.pop();
        SPEC = builder.build();
    }

    private CharacterConfig() {
    }

    public static boolean active(MinecraftServer server) {
        Boolean override = forced;
        if (override != null) {
            return override;
        }
        return switch (MODE.get()) {
            case ON -> true;
            case OFF -> false;
            case AUTO -> server.isDedicatedServer() || FMLEnvironment.production;
        };
    }

    /** Essais seulement : {@code null} rend la décision à la configuration. */
    public static void forceForTests(@Nullable Boolean active) {
        forced = active;
    }
}
