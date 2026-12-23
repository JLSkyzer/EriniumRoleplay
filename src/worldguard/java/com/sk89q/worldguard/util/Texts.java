package com.sk89q.worldguard.util;

import com.sk89q.worldedit.util.formatting.text.Component;
import com.sk89q.worldedit.util.formatting.text.TextComponent;
import com.sk89q.worldedit.util.formatting.text.TranslatableComponent;
import com.sk89q.worldedit.util.formatting.text.format.TextColor;

/**
 * Erinium : les textes du cœur repris sont des clés que le client du joueur traduit (la console les lit en anglais,
 * langue du serveur). Un argument qui n'est pas un composant est montré tel quel.
 */
public final class Texts {

    private Texts() {
    }

    public static TranslatableComponent of(String key, Object... args) {
        Component[] parts = new Component[args.length];
        for (int i = 0; i < args.length; i++) {
            parts[i] = args[i] instanceof Component component ? component : TextComponent.of(String.valueOf(args[i]));
        }
        return TranslatableComponent.of(key, parts);
    }

    /** Une réponse de commande, dans la couleur des messages de WorldEdit. */
    public static Component message(String key, Object... args) {
        return of(key, args).color(TextColor.LIGHT_PURPLE);
    }

    /** Le nom d'un type de région ({@code cuboid}, {@code poly2d}, {@code global}). */
    public static TranslatableComponent kind(String type) {
        return of("rg.type." + type);
    }

    private static final String SEPARATOR = "\u001f";

    /**
     * Le nom d'une tâche de fond : le superviseur ne garde qu'une chaîne, on y range la clé et ses arguments.
     * {@link #taskName} la relit.
     */
    public static String task(String key, Object... args) {
        StringBuilder name = new StringBuilder(key);
        for (Object arg : args) {
            name.append(SEPARATOR).append(arg);
        }
        return name.toString();
    }

    public static Component taskName(String name) {
        String[] parts = name.split(SEPARATOR, -1);
        if (!parts[0].startsWith("rg.") && !parts[0].startsWith("wg.")) {
            return TextComponent.of(name);
        }
        return of(parts[0], (Object[]) java.util.Arrays.copyOfRange(parts, 1, parts.length));
    }

    /** Une erreur de commande, à lancer : le pont des commandes l'écrit en rouge. */
    public static TranslatedCommandException error(String key, Object... args) {
        return new TranslatedCommandException(of(key, args));
    }
}
