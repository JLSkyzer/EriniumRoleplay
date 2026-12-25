package fr.eriniumgroup.roleplay.protection.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.sk89q.minecraft.util.commands.CommandException;
import com.sk89q.minecraft.util.commands.CommandPermissionsException;
import com.sk89q.minecraft.util.commands.CommandUsageException;
import com.sk89q.minecraft.util.commands.CommandsManager;
import com.sk89q.minecraft.util.commands.MissingNestedCommandException;
import com.sk89q.minecraft.util.commands.SimpleInjector;
import com.sk89q.minecraft.util.commands.WrappedCommandException;
import com.sk89q.worldedit.extension.platform.Actor;
import com.sk89q.worldedit.forge.ForgeAdapter;
import com.sk89q.worldedit.util.formatting.text.Component;
import com.sk89q.worldedit.util.formatting.text.format.TextColor;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.commands.ProtectionCommands;
import com.sk89q.worldguard.util.Texts;
import com.sk89q.worldguard.util.TranslatedCommandException;
import fr.eriniumgroup.roleplay.core.rights.Right;
import fr.eriniumgroup.roleplay.core.rights.Rights;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeLocalPlayer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * {@code /rg}, {@code /region}, {@code /regions} : Brigadier prend la ligne entiere, le lecteur de commandes de
 * WorldGuard (celui de WorldEdit) la decoupe, comme sous Bukkit.
 */
public final class RegionCommandBridge {

    private static final Logger LOGGER = LoggerFactory.getLogger("WorldGuard");

    private final CommandsManager<Actor> commands = new CommandsManager<>() {
        @Override
        public boolean hasPermission(Actor actor, String permission) {
            return actor.hasPermission(permission);
        }
    };

    private RegionCommandBridge() {
        commands.setInjector(new SimpleInjector(WorldGuard.getInstance()));
        commands.register(ProtectionCommands.class);
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        RegionCommandBridge bridge = new RegionCommandBridge();
        for (String label : List.of("rg", "region", "regions")) {
            dispatcher.register(Commands.literal(label)
                    .requires(source -> Rights.allows(source, Right.REGION_COMMAND))
                    .executes(context -> bridge.run(context.getSource(), ""))
                    .then(Commands.argument("args", StringArgumentType.greedyString())
                            .executes(context -> bridge.run(context.getSource(),
                                    StringArgumentType.getString(context, "args")))));
        }
    }

    /**
     * Les mots de la ligne. Un texte entre guillemets reste un seul mot, espaces compris : le lecteur de commandes
     * plante sur les mots vides que laisseraient deux espaces a l'interieur.
     */
    public static String[] split(String line) {
        List<String> words = new ArrayList<>();
        int start = 0;
        while (start < line.length()) {
            if (line.charAt(start) == ' ') {
                start++;
                continue;
            }
            int end = endOfQuotedText(line, start);
            if (end < 0) {
                end = line.indexOf(' ', start);
                end = end < 0 ? line.length() : end;
            }
            words.add(line.substring(start, end));
            start = end;
        }
        return words.toArray(String[]::new);
    }

    /** Fin (exclue) du texte entre guillemets qui commence a {@code start}, ou -1 s'il n'y en a pas. */
    private static int endOfQuotedText(String line, int start) {
        char quote = line.charAt(start);
        if (quote != '"' && quote != '\'') {
            return -1;
        }
        for (int i = start + 1; i < line.length(); i++) {
            if (line.charAt(i) == quote && (i + 1 == line.length() || line.charAt(i + 1) == ' ')) {
                return i + 1;
            }
        }
        return -1;
    }

    private int run(CommandSourceStack source, String line) {
        Actor actor = source.getEntity() instanceof ServerPlayer player
                ? ForgeLocalPlayer.of(player)
                : ForgeAdapter.adaptCommandSource(source);
        try {
            execute(actor, split(line));
            return 1;
        } catch (CommandPermissionsException e) {
            error(actor, Texts.of("rg.no_permission"));
        } catch (MissingNestedCommandException e) {
            error(actor, Texts.of("rg.usage", e.getUsage()));
        } catch (CommandUsageException e) {
            error(actor, usageProblem(e.getMessage()));
            error(actor, Texts.of("rg.usage", e.getUsage()));
        } catch (WrappedCommandException e) {
            LOGGER.error("Protection : /rg {} a echoue", line, e.getCause());
            error(actor, Texts.of("rg.failed", String.valueOf(e.getCause().getMessage())));
        } catch (TranslatedCommandException e) {
            error(actor, e.component());
        } catch (CommandException e) {
            actor.printError(e.getMessage());
        }
        return 0;
    }

    private static void error(Actor actor, Component message) {
        actor.print(message.color(TextColor.RED));
    }

    /** Le lecteur de commandes (bibliothèque de WorldEdit) écrit ses fautes en anglais : on les reconnaît. */
    private static Component usageProblem(String message) {
        String said = String.valueOf(message);
        if (said.startsWith("Too few arguments")) {
            return Texts.of("rg.too_few");
        }
        if (said.startsWith("Too many arguments")) {
            return Texts.of("rg.too_many");
        }
        if (said.startsWith("Unknown flag")) {
            return Texts.of("rg.unknown_switch", said.substring(said.indexOf(':') + 1).trim());
        }
        return Texts.of("rg.bad_usage", said);
    }

    /** Traduit les erreurs de WorldEdit et de WorldGuard en messages de commande, comme le plugin. */
    private void execute(Actor actor, String[] args) throws CommandException {
        try {
            commands.execute("region", args, actor, actor);
        } catch (Throwable thrown) {
            Throwable next = thrown;
            do {
                // L'ancien cadre l'a emballée : elle garde sa clé.
                if (next instanceof TranslatedCommandException translated) {
                    throw translated;
                }
                try {
                    WorldGuard.getInstance().getExceptionConverter().convert(next);
                } catch (org.enginehub.piston.exception.CommandException converted) {
                    if (converted.getCause() instanceof CommandException cause) {
                        throw cause;
                    }
                    if (converted.getCause() == null) {
                        // Une de nos erreurs, convertie : elle n'a pas de cause, elle porte sa clé.
                        throw new TranslatedCommandException(converted.getRichMessage());
                    }
                }
                next = next.getCause();
            } while (next != null);
            throw thrown;
        }
    }
}
