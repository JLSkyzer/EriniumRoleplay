package fr.eriniumgroup.roleplay.auth.data;

import fr.eriniumgroup.roleplay.auth.data.PasswordHasher.Hash;

/**
 * Un compte : le pseudo canonique (avec sa casse d'inscription), l'empreinte du mot de passe, la date d'inscription et
 * le drapeau « changement obligatoire » (mot de passe provisoire donné par le staff).
 */
public record Account(String name, Hash hash, long createdAt, boolean mustChange) {
}
