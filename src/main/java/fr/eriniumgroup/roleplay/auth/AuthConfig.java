package fr.eriniumgroup.roleplay.auth;

import fr.eriniumgroup.roleplay.auth.logic.AttemptPolicy.Settings;
import fr.eriniumgroup.roleplay.auth.logic.RememberRules;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.ForgeConfigSpec;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * La configuration de la connexion par mot de passe : un fichier COMMON ({@code config/erinium_roleplay-auth.toml}),
 * lu à un seul endroit.
 *
 * <p>Le module n'est actif que si {@link #active(MinecraftServer)} le dit : par défaut ({@link Mode#AUTO}) seulement sur un
 * <strong>serveur dédié en {@code online-mode=false}</strong>. Un serveur en mode normal est déjà authentifié par Mojang ;
 * une partie solo, le LAN et les GameTests ne sont pas des serveurs dédiés.
 */
public final class AuthConfig {

    public enum Mode {
        /** Actif sur un serveur dédié sans authentification Mojang (le « crack »), inactif sinon. */
        AUTO,
        ON,
        OFF
    }

    public static final ForgeConfigSpec SPEC;

    private static final ForgeConfigSpec.EnumValue<Mode> MODE;
    private static final ForgeConfigSpec.IntValue TIMEOUT_SECONDS;
    private static final ForgeConfigSpec.IntValue MAX_FAILURES;
    private static final ForgeConfigSpec.IntValue BASE_LOCK_SECONDS;
    private static final ForgeConfigSpec.IntValue IP_FAILURES_PER_10_MIN;
    private static final ForgeConfigSpec.IntValue MAX_PENDING_PER_ADDRESS;
    private static final ForgeConfigSpec.IntValue REGISTRATIONS_PER_ADDRESS_PER_DAY;
    private static final ForgeConfigSpec.IntValue MAX_ACCOUNTS;
    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> RESERVED_NAMES;
    private static final ForgeConfigSpec.IntValue REMEMBER_HOURS;
    private static final ForgeConfigSpec.IntValue REMEMBER_ACCOUNTS;
    private static final ForgeConfigSpec.BooleanValue REMEMBER_PRIVATE;

    /** Réservé aux essais : force le module actif ({@code true}) ou inactif ({@code false}) quel que soit le serveur. */
    @Nullable
    private static volatile Boolean forced;
    @Nullable
    private static volatile Integer forcedTimeoutTicks;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.push("auth");
        MODE = builder.comment("AUTO : actif seulement sur un serveur dédié en online-mode=false. ON : toujours. OFF : jamais.")
                .defineEnum("mode", Mode.AUTO);
        TIMEOUT_SECONDS = builder.comment("Temps laissé à un joueur pour se connecter avant d'être renvoyé (secondes).")
                .defineInRange("timeoutSeconds", 300, 30, 3600);
        MAX_FAILURES = builder.comment("Échecs d'un même couple (pseudo, adresse) avant verrouillage.")
                .defineInRange("maxFailures", 5, 1, 100);
        BASE_LOCK_SECONDS = builder.comment("Durée du premier verrouillage (secondes) ; doublée à chaque verrou suivant.")
                .defineInRange("baseLockSeconds", 300, 10, 86_400);
        IP_FAILURES_PER_10_MIN = builder.comment("Échecs par adresse en 10 minutes avant refus (0 = aucun plafond, utile derrière un proxy).")
                .defineInRange("ipFailuresPer10Min", 20, 0, 10_000);
        MAX_PENDING_PER_ADDRESS = builder.comment("Sessions non connectées simultanées par adresse.")
                .defineInRange("maxPendingPerAddress", 2, 1, 50);
        REGISTRATIONS_PER_ADDRESS_PER_DAY = builder.comment("Inscriptions par adresse et par jour.")
                .defineInRange("registrationsPerAddressPerDay", 3, 1, 1000);
        MAX_ACCOUNTS = builder.comment("Nombre maximal de comptes.")
                .defineInRange("maxAccounts", 5000, 1, 1_000_000);
        RESERVED_NAMES = builder.comment("Pseudos qu'on ne peut pas s'inscrire soi-même (en plus des opérateurs du serveur) : le staff les crée avec /auth create.")
                .defineListAllowEmpty("reservedNames", List.of(), value -> value instanceof String);
        REMEMBER_HOURS = builder.comment(
                        "Reconnexion automatique : un joueur qui revient depuis la même adresse, dans ce nombre d'heures après",
                        "avoir saisi son mot de passe, n'a pas à le retaper (0 = désactivé).",
                        "ATTENTION : derrière un proxy, un tunnel, une redirection de port Docker ou tout relais qui ne transmet",
                        "pas l'adresse réelle, tous les joueurs ont la même adresse : mettre 0.")
                .defineInRange("rememberAddressHours", 24, 0, 720);
        REMEMBER_ACCOUNTS = builder.comment(
                        "Au-delà de ce nombre de comptes retenus à la même adresse, aucun d'eux n'est reconnecté sans mot de passe.",
                        "1 : un foyer, une école ou un proxy redemande le mot de passe dès que deux comptes s'en servent.")
                .defineInRange("rememberMaxAccountsPerAddress", 1, 1, 100);
        REMEMBER_PRIVATE = builder.comment(
                        "Retenir aussi les adresses de réseau privé (192.168.x.x, 10.x.x.x, 172.16 à 31...). À n'activer que pour",
                        "un serveur joué en réseau local : derrière Docker, un routeur ou un tunnel, tous les joueurs d'Internet",
                        "arrivent sous une même adresse privée et l'un pourrait entrer sur le compte d'un autre.")
                .define("rememberPrivateAddresses", false);
        builder.pop();
        SPEC = builder.build();
    }

    private AuthConfig() {
    }

    public static Mode mode() {
        return MODE.get();
    }

    /** Le module est-il actif pour ce serveur ? Décidé à l'arrivée de chaque joueur. */
    public static boolean active(MinecraftServer server) {
        Boolean override = forced;
        if (override != null) {
            return override;
        }
        return switch (mode()) {
            case ON -> true;
            case OFF -> false;
            case AUTO -> server.isDedicatedServer() && !server.usesAuthentication();
        };
    }

    /** Essais seulement : {@code null} rend la décision à la configuration. */
    public static void forceForTests(@Nullable Boolean active) {
        forced = active;
    }

    /** Le délai pour se connecter, en ticks du serveur (20 par seconde). */
    public static int timeoutTicks() {
        Integer override = forcedTimeoutTicks;
        return override != null ? override : TIMEOUT_SECONDS.get() * 20;
    }

    /** Essais seulement : un délai court en ticks ; {@code null} rend la décision à la configuration. */
    public static void forceTimeoutTicksForTests(@Nullable Integer ticks) {
        forcedTimeoutTicks = ticks;
    }

    public static Settings settings() {
        return new Settings(MAX_FAILURES.get(), BASE_LOCK_SECONDS.get() * 1000L, IP_FAILURES_PER_10_MIN.get(),
                MAX_PENDING_PER_ADDRESS.get(), REGISTRATIONS_PER_ADDRESS_PER_DAY.get(), MAX_ACCOUNTS.get());
    }

    /** La reconnexion par adresse : durée (0 : éteinte) et nombre de comptes admis à une même adresse. */
    public static RememberRules.Settings remember() {
        return new RememberRules.Settings(REMEMBER_HOURS.get() * 3_600_000L, REMEMBER_ACCOUNTS.get(),
                REMEMBER_PRIVATE.get());
    }

    /** Les pseudos de la configuration, en minuscules ; les opérateurs sont ajoutés par l'appelant. */
    public static Set<String> reservedNames() {
        Set<String> names = new HashSet<>();
        for (String name : RESERVED_NAMES.get()) {
            names.add(name.toLowerCase(Locale.ROOT));
        }
        return names;
    }
}
