package fr.eriniumgroup.roleplay.auth.data;

import fr.eriniumgroup.roleplay.auth.data.PasswordHasher.Hash;

import javax.annotation.Nullable;

/**
 * Un compte : le pseudo canonique (avec sa casse d'inscription), l'empreinte du mot de passe, la date d'inscription, le
 * drapeau « changement obligatoire » (mot de passe provisoire donné par le staff) et, pour la reconnexion automatique,
 * l'adresse depuis laquelle le mot de passe a été saisi pour la dernière fois.
 */
public record Account(String name, Hash hash, long createdAt, boolean mustChange, @Nullable Remembered remembered) {

    /** Une adresse retenue et l'instant de la saisie du mot de passe. L'adresse ne s'imprime jamais. */
    public record Remembered(String address, long at) {
        @Override
        public String toString() {
            return "Remembered[address=***, at=" + at + "]";
        }
    }

    public Account(String name, Hash hash, long createdAt, boolean mustChange) {
        this(name, hash, createdAt, mustChange, null);
    }

    public Account withRemembered(@Nullable Remembered next) {
        return new Account(name, hash, createdAt, mustChange, next);
    }
}
