package fr.eriniumgroup.roleplay.client.web;

import fr.eriniumgroup.mcef.client.web.ModPages;
import fr.eriniumgroup.roleplay.core.Reference;

/**
 * Les pages du mod pour la bibliothèque {@code erinium_mcef} : servies depuis {@code assets/erinium_roleplay/html/}
 * ({@code mod://erinium_roleplay/...}), leurs textes pris dans les fichiers de langue du mod. La bibliothèque est
 * cliente : cette classe ne se charge que depuis du code client.
 */
public final class RoleplayPages {

    public static final ModPages PAGES = new ModPages(Reference.MOD_ID);

    private RoleplayPages() {
    }
}
