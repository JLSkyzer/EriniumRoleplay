package fr.eriniumgroup.roleplay.protection.logic;

/** Qui a le droit de demander quoi à la page des régions. */
public final class PageRules {
    public enum Role { STAFF, OWNER }

    private PageRules() {
    }

    /** @param owns le joueur est propriétaire de la région visée (parentes comprises, comme WorldGuard). */
    public static boolean allowed(Role role, boolean owns, PageRequest request) {
        if (role == Role.STAFF) {
            return true;
        }
        return switch (request.action()) {
            case OPEN, CLOSE -> true;
            // Sans région, ce n'est qu'un changement de monde.
            case SELECT -> request.region().isEmpty() || owns;
            case ADD_PERSON, REMOVE_PERSON -> owns && "members".equals(request.args().get("role"));
            case OWNER_ACCESS -> owns;
            case FLAG -> owns && isMessage(request.args().get("flag")) && !request.args().containsKey("groupe");
            default -> false;
        };
    }

    private static boolean isMessage(String flag) {
        return "greeting".equals(flag) || "farewell".equals(flag);
    }
}
