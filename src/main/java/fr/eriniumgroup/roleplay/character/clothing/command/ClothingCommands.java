package fr.eriniumgroup.roleplay.character.clothing.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import fr.eriniumgroup.roleplay.character.clothing.ClothingCatalog;
import fr.eriniumgroup.roleplay.character.clothing.Clothes;
import fr.eriniumgroup.roleplay.character.clothing.Worn;
import fr.eriniumgroup.roleplay.character.clothing.item.ClothingItem;
import fr.eriniumgroup.roleplay.core.rights.Right;
import fr.eriniumgroup.roleplay.core.rights.Rights;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collection;
import java.util.Optional;

/**
 * {@code /vetement donner <joueurs> <pièce> [coloris]} et {@code /vetement tenue <joueurs> <tenue>} : les objets vont
 * dans l'inventaire. La pièce se tape comme au catalogue ({@code haut/pull_marin}).
 */
public final class ClothingCommands {

    private static final SuggestionProvider<CommandSourceStack> PIECES = (context, builder) ->
            SharedSuggestionProvider.suggest(ClothingCatalog.get().pieces().stream().map(ClothingCatalog.Piece::id),
                    builder);
    private static final SuggestionProvider<CommandSourceStack> OUTFITS = (context, builder) ->
            SharedSuggestionProvider.suggest(ClothingCatalog.get().outfits().stream().map(ClothingCatalog.Outfit::id),
                    builder);

    private ClothingCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("vetement")
                .requires(source -> Rights.allows(source, Right.CLOTHING_GIVE))
                .then(Commands.literal("donner")
                        .then(Commands.argument("joueurs", EntityArgument.players())
                                .then(Commands.argument("piece", ResourceLocationArgument.id()).suggests(PIECES)
                                        .executes(context -> give(context.getSource(),
                                                EntityArgument.getPlayers(context, "joueurs"),
                                                ResourceLocationArgument.getId(context, "piece"), 0))
                                        .then(Commands.argument("variante", IntegerArgumentType.integer(0))
                                                .executes(context -> give(context.getSource(),
                                                        EntityArgument.getPlayers(context, "joueurs"),
                                                        ResourceLocationArgument.getId(context, "piece"),
                                                        IntegerArgumentType.getInteger(context, "variante")))))))
                .then(Commands.literal("tenue")
                        .then(Commands.argument("joueurs", EntityArgument.players())
                                .then(Commands.argument("tenue", StringArgumentType.word()).suggests(OUTFITS)
                                        .executes(context -> outfit(context.getSource(),
                                                EntityArgument.getPlayers(context, "joueurs"),
                                                StringArgumentType.getString(context, "tenue")))))));
    }

    private static int give(CommandSourceStack source, Collection<ServerPlayer> targets, ResourceLocation id,
                            int variant) throws CommandSyntaxException {
        // « haut/pull_marin » tapé sans préfixe est lu dans l'espace de noms « minecraft ».
        Optional<ClothingCatalog.Piece> piece = ClothingCatalog.get().piece(id.getPath());
        if (piece.isEmpty()) {
            source.sendFailure(Component.translatable("clothing.cmd.unknown_piece", id.getPath()));
            return 0;
        }
        Component name = Component.translatable(piece.get().nameKey());
        if (variant >= piece.get().variants().size()) {
            source.sendFailure(Component.translatable("clothing.cmd.unknown_variant", name, variant));
            return 0;
        }
        for (ServerPlayer target : targets) {
            Clothes.give(target, ClothingItem.of(piece.get().id(), variant));
            source.sendSuccess(() -> Component.translatable("clothing.cmd.give", name,
                    target.getGameProfile().getName()), true);
        }
        return targets.size();
    }

    private static int outfit(CommandSourceStack source, Collection<ServerPlayer> targets, String id) {
        Optional<ClothingCatalog.Outfit> outfit = ClothingCatalog.get().outfit(id);
        if (outfit.isEmpty()) {
            source.sendFailure(Component.translatable("clothing.cmd.unknown_outfit", id));
            return 0;
        }
        for (ServerPlayer target : targets) {
            for (Worn worn : outfit.get().pieces()) {
                Clothes.give(target, ClothingItem.of(worn.piece(), worn.variant()));
            }
            source.sendSuccess(() -> Component.translatable("clothing.cmd.outfit",
                    Component.translatable(outfit.get().nameKey()), target.getGameProfile().getName()), true);
        }
        return targets.size();
    }
}
