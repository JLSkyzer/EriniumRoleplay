package com.sk89q.worldguard.util;

import com.sk89q.worldedit.util.formatting.text.Component;
import com.sk89q.worldedit.util.formatting.text.TranslatableComponent;

/**
 * Erinium : une erreur de commande dite par une clé de traduction. Voir {@link Texts#error}.
 * <p>
 * Pas un {@code CommandException} de l'ancien cadre : depuis une tâche de fond, {@code AsyncCommandBuilder} ne passe
 * pas ceux-là au convertisseur et n'en garde que le texte, la clé s'afficherait telle quelle. Un
 * {@code catch (CommandException)} ne l'attrape donc pas : l'ajouter à côté quand il le faut.
 */
public class TranslatedCommandException extends RuntimeException {

    private final transient Component component;

    TranslatedCommandException(TranslatableComponent component) {
        super(component.key());
        this.component = component;
    }

    public Component component() {
        return component;
    }
}
