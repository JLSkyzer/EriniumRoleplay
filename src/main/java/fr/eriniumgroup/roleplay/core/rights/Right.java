package fr.eriniumgroup.roleplay.core.rights;

/**
 * Les droits propres au mod : leur nœud dans erinium_rank_renewed et, quand aucun rang ne le définit (ou sans le mod de
 * rangs), le niveau d'opérateur qui les donne.
 */
public enum Right {
    AUTH_CREATE("erinium_roleplay.auth.create", 3),
    AUTH_RESET("erinium_roleplay.auth.reset", 3),
    AUTH_UNLOCK("erinium_roleplay.auth.unlock", 3),
    CHARACTER_ADMINSKIN("erinium_roleplay.character.adminskin", 2),
    CHARACTER_WIPE("erinium_roleplay.character.wipe", 2),
    CHARACTER_SET_SLOTS("erinium_roleplay.character.set_slots", 2),
    CHARACTER_CARD("erinium_roleplay.character.card", 2),
    /** {@code /vetement}. */
    CLOTHING_GIVE("erinium_roleplay.clothing.give", 2),
    /** Taper {@code /rg} ; chaque sous-commande demande ensuite son nœud {@code worldguard.*}. */
    REGION_COMMAND("erinium_roleplay.region.command", 2),
    /** La page Cadastre en staff : toutes les régions, toutes les actions. */
    REGION_STAFF("erinium_roleplay.region.staff", 2);

    /** Nombre d'emplacements de personnage (entier) ; celui que donne {@code /personnage emplacements} reste acquis. */
    public static final String CHARACTER_SLOTS = "erinium_roleplay.character.slots";

    private final String node;
    private final int level;

    Right(String node, int level) {
        this.node = node;
        this.level = level;
    }

    public String node() {
        return node;
    }

    public int level() {
        return level;
    }
}
