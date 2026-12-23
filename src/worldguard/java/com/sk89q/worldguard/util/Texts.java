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

    /** Une erreur de commande, à lancer : le pont des commandes l'écrit en rouge. */
    public static TranslatedCommandException error(String key, Object... args) {
        return new TranslatedCommandException(of(key, args));
    }
}
