package fr.eriniumgroup.roleplay.character.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.authlib.GameProfile;
import fr.eriniumgroup.roleplay.character.CharacterService;
import fr.eriniumgroup.roleplay.character.data.CharacterData;
import fr.eriniumgroup.roleplay.core.rights.Right;
import fr.eriniumgroup.roleplay.core.rights.Rights;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collection;

/**
 * {@code /adminskin}, {@code /wipe} et {@code /personnage} : réservés au staff, un droit par commande (voir
 * {@link Right}).
 */
public final class CharacterCommands {

    private CharacterCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("adminskin")
                .requires(source -> Rights.allows(source, Right.CHARACTER_ADMINSKIN))
                .then(Commands.argument("joueur", EntityArgument.player())
                        .executes(context -> edit(context.getSource(), EntityArgument.getPlayer(context, "joueur")))));
        dispatcher.register(Commands.literal("wipe")
                .requires(source -> Rights.allows(source, Right.CHARACTER_WIPE))
                .then(Commands.argument("joueur", GameProfileArgument.gameProfile())
                        .executes(context -> wipe(context.getSource(),
                                GameProfileArgument.getGameProfiles(context, "joueur")))));
        dispatcher.register(Commands.literal("personnage")
                .requires(source -> Rights.allows(source, Right.CHARACTER_SET_SLOTS)
                        || Rights.allows(source, Right.CHARACTER_CARD))
                .then(Commands.literal("emplacements")
                        .requires(source -> Rights.allows(source, Right.CHARACTER_SET_SLOTS))
                        .then(Commands.argument("joueur", GameProfileArgument.gameProfile())
                                .then(Commands.argument("nombre",
                                                IntegerArgumentType.integer(1, CharacterData.MAX_SLOTS))
                                        .executes(context -> slots(context.getSource(),
                                                GameProfileArgument.getGameProfiles(context, "joueur"),
                                                IntegerArgumentType.getInteger(context, "nombre"))))))
                .then(Commands.literal("carte")
                        .requires(source -> Rights.allows(source, Right.CHARACTER_CARD))
                        .then(Commands.argument("joueur", EntityArgument.player())
                                .executes(context -> card(context.getSource(),
                                        EntityArgument.getPlayer(context, "joueur"))))));
    }

    private static int edit(CommandSourceStack source, ServerPlayer target) throws CommandSyntaxException {
        String name = target.getGameProfile().getName();
        if (!CharacterService.startEdit(target)) {
            source.sendFailure(Component.translatable("character.cmd.no_character", name));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("character.cmd.edit", name), true);
        return 1;
    }

    private static int wipe(CommandSourceStack source, Collection<GameProfile> targets) {
        int wiped = 0;
        for (GameProfile target : targets) {
            if (CharacterService.wipe(source.getServer(), target.getId()) == 0) {
                source.sendFailure(Component.translatable("character.cmd.no_character", target.getName()));
            } else {
                wiped++;
                source.sendSuccess(() -> Component.translatable("character.cmd.wipe", target.getName()), true);
            }
        }
        return wiped;
    }

    private static int slots(CommandSourceStack source, Collection<GameProfile> targets, int count) {
        for (GameProfile target : targets) {
            CharacterData.get(source.getServer()).setSlots(target.getId(), count);
            source.sendSuccess(() -> Component.translatable("character.cmd.slots", target.getName(), count), true);
        }
        return targets.size();
    }

    private static int card(CommandSourceStack source, ServerPlayer target) {
        String name = target.getGameProfile().getName();
        if (!CharacterService.reissueCard(target)) {
            source.sendFailure(Component.translatable("character.cmd.no_character", name));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("character.cmd.card", name), true);
        return 1;
    }
}
