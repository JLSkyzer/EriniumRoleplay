package fr.eriniumgroup.roleplay.protection.logic;

import com.sk89q.worldguard.protection.FailedLoadRegionSet;

import com.sk89q.worldguard.protection.flags.Flags;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import javax.annotation.Nullable;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Les refus tels que le joueur les reçoit : des clés que son client traduit. La valeur par défaut des trois flags de
 * message est une clé ({@code protection.deny…}) ; toute autre valeur est un texte du staff, envoyé tel quel.
 */
public final class DenyMessages {

    private static final Pattern CODE = Pattern.compile("\u00a7(.)");

    private DenyMessages() {
    }

    /** Le nom d'un geste refusé : {@code protection.what.<geste>}. */
    public static Component what(String gesture, Object... args) {
        return Component.translatable("protection.what." + gesture, args);
    }

    /**
     * Le message par défaut que désigne cette valeur, traduit par le client ; {@code null} si c'est un texte du staff.
     * Le refus d'un geste exige de le nommer : sans lui, il n'y a rien à traduire.
     */
    @Nullable
    public static Component standard(String message, @Nullable Component what) {
        if (message.equals(Flags.DENY_MESSAGE.getDefault())) {
            return what == null ? null : refusal(message, what);
        }
        if (message.equals(Flags.ENTRY_DENY_MESSAGE.getDefault()) || message.equals(Flags.EXIT_DENY_MESSAGE.getDefault())
                || message.equals(FailedLoadRegionSet.DENY_KEY)) {
            return refusal(message);
        }
        return null;
    }

    /** Le texte du staff, chaque {@code %what%} remplacé par le geste, dans la couleur où il se trouve. */
    public static Component custom(String text, Component what) {
        String[] parts = text.split(Pattern.quote("%what%"), -1);
        MutableComponent message = Component.empty();
        StringBuilder before = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            // Un code § ne vaut que dans son littéral : chaque morceau reprend ceux qui couraient avant le geste.
            message.append(Component.literal(codesAtEndOf(before) + parts[i]));
            before.append(parts[i]);
            if (i < parts.length - 1) {
                message.append(what.copy().withStyle(styleAtEndOf(before)));
            }
        }
        return message;
    }

    private static Component refusal(String key, Object... args) {
        return Component.empty()
                .append(Component.translatable("protection.deny.hey").withStyle(ChatFormatting.RED, ChatFormatting.BOLD))
                .append(" ")
                .append(Component.translatable(key, args).withStyle(ChatFormatting.GRAY));
    }

    /** Les codes {@code §} encore actifs à la fin d'un texte : une couleur ou {@code §r} efface ceux d'avant. */
    private static String codesAtEndOf(CharSequence text) {
        StringBuilder active = new StringBuilder();
        Matcher codes = CODE.matcher(text);
        while (codes.find()) {
            ChatFormatting format = ChatFormatting.getByCode(codes.group(1).charAt(0));
            if (format == null) {
                continue;
            }
            if (format == ChatFormatting.RESET || format.isColor()) {
                active.setLength(0);
            }
            if (format != ChatFormatting.RESET) {
                active.append(codes.group());
            }
        }
        return active.toString();
    }

    /** La mise en forme en cours à la fin d'un texte à codes {@code §} : un composant ajouté ensuite ne l'hérite pas. */
    private static Style styleAtEndOf(CharSequence text) {
        Style style = Style.EMPTY;
        Matcher codes = CODE.matcher(text);
        while (codes.find()) {
            ChatFormatting format = ChatFormatting.getByCode(codes.group(1).charAt(0));
            if (format != null) {
                style = style.applyLegacyFormat(format);
            }
        }
        return style;
    }
}
