package fr.eriniumgroup.roleplay.auth.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import fr.eriniumgroup.roleplay.auth.AuthFeature;
import fr.eriniumgroup.roleplay.auth.AuthResult;
import fr.eriniumgroup.roleplay.auth.logic.AuthRules;
import fr.eriniumgroup.roleplay.core.Reference;
import fr.eriniumgroup.roleplay.core.rights.Right;
import fr.eriniumgroup.roleplay.core.rights.Rights;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.security.SecureRandom;
import java.util.ArrayList;

/**
 * Les commandes de la connexion par mot de passe.
 *
 * <ul>
 *   <li>{@code /auth create|reset|unlock <pseudo>} : un droit par commande (voir {@link Right} ; opérateur de niveau 3 par
 *       défaut), pour un joueur <strong>connecté</strong>, ou la console. Un opérateur dont la session n'est pas connectée est déjà arrêté par {@code core.hold.HoldGuard} ; la condition
 *       d'ici double ce filet pour que la commande n'apparaisse même pas.</li>
 *   <li>{@code /motdepasse} : un joueur connecté demande la page de changement de mot de passe.</li>
 *   <li>{@code /deconnexion} : un joueur connecté fait oublier l'adresse retenue ; à sa prochaine arrivée, son mot de
 *       passe lui sera redemandé. Il reste en jeu.</li>
 * </ul>
 *
 * Le mot de passe provisoire est tiré au hasard, jamais saisi : la commande elle-même (que vanilla journalise) ne le
 * contient donc pas. Il n'est montré qu'à l'auteur, sans diffusion aux autres opérateurs.
 */
public final class AuthCommand {

    /** Sans les caractères qui se confondent à la lecture (0 O, 1 l I) : le staff le dicte au joueur. */
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";
    private static final int TEMPORARY_LENGTH = 12;
    private static final SecureRandom RANDOM = new SecureRandom();

    private AuthCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("auth")
                .requires(source -> may(source, Right.AUTH_CREATE) || may(source, Right.AUTH_RESET)
                        || may(source, Right.AUTH_UNLOCK))
                .then(Commands.literal("create").requires(source -> may(source, Right.AUTH_CREATE)).then(Commands.argument("pseudo", StringArgumentType.word())
                        .executes(context -> create(context.getSource(), StringArgumentType.getString(context, "pseudo")))))
                .then(Commands.literal("reset").requires(source -> may(source, Right.AUTH_RESET)).then(Commands.argument("pseudo", StringArgumentType.word())
                        .executes(context -> reset(context.getSource(), StringArgumentType.getString(context, "pseudo")))))
                .then(Commands.literal("unlock").requires(source -> may(source, Right.AUTH_UNLOCK)).then(Commands.argument("pseudo", StringArgumentType.word())
                        .executes(context -> unlock(context.getSource(), StringArgumentType.getString(context, "pseudo"))))));
        dispatcher.register(Commands.literal("motdepasse")
                .requires(source -> source.getEntity() instanceof ServerPlayer player && AuthFeature.canChangePassword(player))
                .executes(context -> {
                    AuthFeature.openChange(context.getSource().getPlayerOrException());
                    return 1;
                }));
        dispatcher.register(Commands.literal("deconnexion")
                .requires(source -> source.getEntity() instanceof ServerPlayer player && AuthFeature.canChangePassword(player))
                .executes(context -> forget(context.getSource(), context.getSource().getPlayerOrException())));
    }

    private static int forget(CommandSourceStack source, ServerPlayer player) {
        Reference.LOGGER.info("[auth] {} lance /deconnexion", source.getTextName());
        AuthFeature.forgetAddress(player, result -> {
            if (result == AuthResult.OK) {
                source.sendSuccess(() -> Component.translatable("auth.cmd.logout.ok"), false);
            } else {
                source.sendFailure(Component.translatable("auth.cmd.logout.error"));
            }
        });
        return 1;
    }

    private static boolean may(CommandSourceStack source, Right right) {
        if (!Rights.allows(source, right)) {
            return false;
        }
        return !(source.getEntity() instanceof ServerPlayer player) || !AuthFeature.frozen(player);
    }

    private static int create(CommandSourceStack source, String name) {
        char[] temporary = temporaryPassword();
        String shown = new String(temporary);
        AuthFeature.audit(source, "create", name);
        AuthFeature.service(source.getServer()).createByStaff(name, temporary, result -> {
            AuthFeature.auditResult(source, "create", name, result);
            if (result == AuthResult.OK) {
                source.sendSuccess(() -> Component.translatable("auth.cmd.create.ok", name, shown), false);
            } else {
                source.sendFailure(failure(result, name));
            }
        });
        return 1;
    }

    private static int reset(CommandSourceStack source, String name) {
        char[] temporary = temporaryPassword();
        String shown = new String(temporary);
        AuthFeature.audit(source, "reset", name);
        AuthFeature.service(source.getServer()).resetByStaff(name, temporary, result -> {
            AuthFeature.auditResult(source, "reset", name, result);
            if (result != AuthResult.OK) {
                source.sendFailure(failure(result, name));
                return;
            }
            // Le compte garde son identité ; la session en cours du pseudo est fermée, elle ne survit pas à la remise.
            for (ServerPlayer player : new ArrayList<>(source.getServer().getPlayerList().getPlayers())) {
                if (player.getGameProfile().getName().equalsIgnoreCase(name)) {
                    player.connection.disconnect(Component.translatable("auth.kick.reset"));
                }
            }
            source.sendSuccess(() -> Component.translatable("auth.cmd.reset.ok", name, shown), false);
        });
        return 1;
    }

    private static int unlock(CommandSourceStack source, String name) {
        AuthFeature.audit(source, "unlock", name);
        AuthFeature.service(source.getServer()).unlock(AuthRules.key(name));
        source.sendSuccess(() -> Component.translatable("auth.cmd.unlock.ok", name), false);
        return 1;
    }

    private static Component failure(AuthResult result, String name) {
        String key = switch (result) {
            case NAME_INVALID -> "auth.cmd.error.invalid_name";
            case NAME_RESERVED -> "auth.cmd.error.exists";
            case NEED_REGISTER -> "auth.cmd.error.no_account";
            case BLOCKED -> "auth.cmd.error.blocked";
            default -> "auth.cmd.error.other";
        };
        return Component.translatable(key, name);
    }

    private static char[] temporaryPassword() {
        char[] password = new char[TEMPORARY_LENGTH];
        for (int i = 0; i < password.length; i++) {
            password[i] = ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length()));
        }
        return password;
    }
}
