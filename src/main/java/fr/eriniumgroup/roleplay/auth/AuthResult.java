package fr.eriniumgroup.roleplay.auth;

/** Le résultat d'une demande d'authentification ; la page le traduit en message (fr/en) par la clé {@code auth.page.result.<NOM>}. */
public enum AuthResult {
    /** Connecté. */
    OK,
    /** Mot de passe provisoire correct : il faut en choisir un nouveau avant de jouer. */
    MUST_CHANGE,
    /** Aucun compte sous ce pseudo (connexion) ou compte inexistant (réinitialisation). */
    NEED_REGISTER,
    BAD_CREDENTIALS,
    /** Trop d'échecs de ce couple (pseudo, adresse) ou de cette adresse : réessayer plus tard. */
    LOCKED,
    /** Une demande est déjà en cours pour cette session, ou le serveur est saturé. */
    BUSY,
    /** Fichier des comptes illisible ou écriture impossible : rien n'est possible tant que le staff n'a pas réparé. */
    BLOCKED,
    /** Le pseudo n'a pas la casse du compte (« alice » pour « Alice »). */
    NAME_MISMATCH,
    NAME_INVALID,
    /** Pseudo réservé (opérateur, liste de la configuration), déjà pris ou trop ressemblant à un autre. */
    NAME_RESERVED,
    REGISTRATION_LIMIT,
    WEAK_PASSWORD,
    MISMATCH
}
