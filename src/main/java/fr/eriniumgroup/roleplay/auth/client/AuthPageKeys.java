package fr.eriniumgroup.roleplay.auth.client;

import java.util.List;

/**
 * Les clés de traduction que la page de connexion reçoit déjà résolues, dans la langue du joueur. La page elle-même n'a
 * aucun texte. Un test vérifie que cette liste est exactement l'ensemble des clés {@code auth.page.*} des fichiers de
 * langue : ajouter une clé à l'un sans l'autre échoue.
 */
public final class AuthPageKeys {

    public static final List<String> ALL = List.of(
            "auth.page.title.register", "auth.page.title.login", "auth.page.title.change", "auth.page.title.blocked",
            "auth.page.intro.register", "auth.page.intro.login", "auth.page.intro.change", "auth.page.intro.change_free",
            "auth.page.intro.blocked",
            "auth.page.account",
            "auth.page.field.password", "auth.page.field.confirm", "auth.page.field.current", "auth.page.field.new",
            "auth.page.show", "auth.page.hide", "auth.page.hint.rules",
            "auth.page.submit.register", "auth.page.submit.login", "auth.page.submit.change",
            "auth.page.close", "auth.page.quit", "auth.page.forgot", "auth.page.timer", "auth.page.working", "auth.page.offline",
            "auth.page.changed",
            "auth.page.result.MUST_CHANGE", "auth.page.result.NEED_REGISTER", "auth.page.result.BAD_CREDENTIALS",
            "auth.page.result.LOCKED", "auth.page.result.BUSY", "auth.page.result.BLOCKED",
            "auth.page.result.NAME_MISMATCH", "auth.page.result.NAME_INVALID", "auth.page.result.NAME_RESERVED",
            "auth.page.result.REGISTRATION_LIMIT", "auth.page.result.WEAK_PASSWORD", "auth.page.result.MISMATCH");

    private AuthPageKeys() {
    }
}
