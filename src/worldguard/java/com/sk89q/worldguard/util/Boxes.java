package com.sk89q.worldguard.util;

import com.sk89q.worldedit.util.formatting.text.Component;
import com.sk89q.worldedit.util.formatting.text.TextComponent;
import com.sk89q.worldedit.util.formatting.text.event.ClickEvent;
import com.sk89q.worldedit.util.formatting.text.event.HoverEvent;
import com.sk89q.worldedit.util.formatting.text.format.TextColor;

import java.util.function.IntFunction;

/**
 * Erinium : la boîte titrée et les pages de WorldEdit, avec un titre et un pied traduisibles (ceux de WorldEdit
 * prennent une chaîne et écrivent « Page 1 of 2 » en anglais).
 */
public final class Boxes {

    public static final int PER_PAGE = 8;
    private static final String BORDER = "----------";

    private Boxes() {
    }

    /** Un titre entre deux traits. */
    public static TextComponent border(Component title) {
        return TextComponent.builder("")
                .append(TextComponent.of(BORDER, TextColor.YELLOW))
                .append(TextComponent.space())
                .append(title)
                .append(TextComponent.space())
                .append(TextComponent.of(BORDER, TextColor.YELLOW))
                .build();
    }

    public static TextComponent box(Component title, Component body) {
        return border(title).append(TextComponent.newline()).append(body);
    }

    /**
     * Une page d'une liste.
     *
     * @param pageCommand la commande des flèches, avec {@code %page%}
     * @param line la ligne d'indice donné
     */
    public static TextComponent page(Component title, String pageCommand, int page, int size, int perPage,
                                     IntFunction<Component> line) throws TranslatedCommandException {
        if (size == 0) {
            return box(title, Texts.of("rg.page.none").color(TextColor.GRAY));
        }
        int pages = (size + perPage - 1) / perPage;
        if (page < 1 || page > pages) {
            throw Texts.error("rg.page.invalid");
        }
        TextComponent box = border(title);
        for (int i = (page - 1) * perPage; i < Math.min(page * perPage, size); i++) {
            box = box.append(TextComponent.newline()).append(line.apply(i));
        }
        TextComponent.Builder footer = TextComponent.builder("");
        if (page > 1) {
            footer.append(arrow("<<< ", pageCommand, page - 1));
        }
        footer.append(Texts.of("rg.page.of", page, pages).color(TextColor.YELLOW));
        if (page < pages) {
            footer.append(arrow(" >>>", pageCommand, page + 1));
        }
        return box.append(TextComponent.newline()).append(footer.build());
    }

    private static Component arrow(String arrow, String pageCommand, int page) {
        return TextComponent.of(arrow, TextColor.GOLD)
                .hoverEvent(HoverEvent.of(HoverEvent.Action.SHOW_TEXT, Texts.of("rg.page.go")))
                .clickEvent(ClickEvent.of(ClickEvent.Action.RUN_COMMAND, pageCommand.replace("%page%", String.valueOf(page))));
    }
}
