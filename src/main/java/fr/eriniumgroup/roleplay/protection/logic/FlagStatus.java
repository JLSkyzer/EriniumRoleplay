package fr.eriniumgroup.roleplay.protection.logic;

import com.sk89q.worldguard.protection.flags.Flag;
import com.sk89q.worldguard.protection.flags.Flags;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Ce que fait reellement chaque flag sur ce serveur. A tenir a jour avec {@code docs/protection-flags.md} : un flag
 * ajoute a {@link Flags} sans etre range ici fait echouer {@code FlagStatusTest}.
 */
public enum FlagStatus {
    /** Applique par le mod ou par le coeur de WorldGuard. */
    ENFORCED,
    /** Enregistre et sauvegarde, mais rien ne l'applique encore. */
    PENDING,
    /** La fonction n'existe pas en 1.20.1. */
    NOT_APPLICABLE;

    private static final Map<Flag<?>, FlagStatus> TABLE = new HashMap<>();

    static {
        list(ENFORCED, List.of(
                Flags.PASSTHROUGH, Flags.NONPLAYER_PROTECTION_DOMAINS,
                Flags.BUILD, Flags.BLOCK_BREAK, Flags.BLOCK_PLACE, Flags.USE, Flags.INTERACT,
                Flags.CHEST_ACCESS, Flags.USE_ANVIL, Flags.SLEEP, Flags.RESPAWN_ANCHORS, Flags.LIGHTER,
                Flags.TRAMPLE_BLOCKS, Flags.FROSTED_ICE_FORM,
                Flags.PVP, Flags.DAMAGE_ANIMALS, Flags.MOB_DAMAGE, Flags.RIDE,
                Flags.PLACE_VEHICLE, Flags.DESTROY_VEHICLE, Flags.ITEM_FRAME_ROTATE,
                Flags.ITEM_DROP, Flags.ITEM_PICKUP, Flags.PISTONS,
                Flags.TNT, Flags.CREEPER_EXPLOSION, Flags.GHAST_FIREBALL, Flags.OTHER_EXPLOSION, Flags.WITHER_DAMAGE,
                Flags.ENTITY_PAINTING_DESTROY, Flags.ENTITY_ITEM_FRAME_DESTROY,
                Flags.TELE_LOC, Flags.TELE_MESSAGE, Flags.DENY_MESSAGE,
                Flags.ENDERDRAGON_BLOCK_DAMAGE, Flags.LAVA_FIRE, Flags.LAVA_HARDEN, Flags.LIGHTNING,
                Flags.MOB_SPAWNING, Flags.DENY_SPAWN, Flags.EXP_DROPS,
                Flags.SNOW_FALL, Flags.SNOW_MELT, Flags.ICE_FORM, Flags.ICE_MELT,
                Flags.FROSTED_ICE_MELT, Flags.MUSHROOMS, Flags.LEAF_DECAY, Flags.GRASS_SPREAD,
                Flags.MYCELIUM_SPREAD, Flags.VINE_GROWTH, Flags.ROCK_GROWTH, Flags.SCULK_GROWTH,
                Flags.CROP_GROWTH, Flags.SOIL_DRY, Flags.MOISTURE_CHANGE, Flags.CORAL_FADE,
                Flags.COPPER_FADE,
                Flags.ENDER_BUILD, Flags.SNOWMAN_TRAILS, Flags.RAVAGER_RAVAGE));
        list(PENDING, List.of(
                Flags.USE_DRIPLEAF, Flags.POTION_SPLASH, Flags.FIREWORK_DAMAGE,
                Flags.FIRE_SPREAD,
                Flags.WATER_FLOW, Flags.LAVA_FLOW,
                Flags.WEATHER_LOCK, Flags.TIME_LOCK,
                Flags.SEND_CHAT, Flags.RECEIVE_CHAT, Flags.BLOCKED_CMDS, Flags.ALLOWED_CMDS,
                Flags.SPAWN_LOC, Flags.INVINCIBILITY, Flags.FALL_DAMAGE, Flags.HEALTH_REGEN, Flags.HUNGER_DRAIN,
                Flags.ENTRY, Flags.EXIT, Flags.EXIT_OVERRIDE, Flags.EXIT_VIA_TELEPORT,
                Flags.ENDERPEARL, Flags.CHORUS_TELEPORT,
                Flags.GREET_MESSAGE, Flags.FAREWELL_MESSAGE, Flags.GREET_TITLE, Flags.FAREWELL_TITLE,
                Flags.NOTIFY_ENTER, Flags.NOTIFY_LEAVE, Flags.GAME_MODE,
                Flags.HEAL_DELAY, Flags.HEAL_AMOUNT, Flags.MIN_HEAL, Flags.MAX_HEAL,
                Flags.FEED_DELAY, Flags.FEED_AMOUNT, Flags.MIN_FOOD, Flags.MAX_FOOD,
                Flags.ENTRY_DENY_MESSAGE, Flags.EXIT_DENY_MESSAGE));
        list(NOT_APPLICABLE, List.of(Flags.WIND_CHARGE_BURST, Flags.BREEZE_WIND_CHARGE));
    }

    private static void list(FlagStatus status, List<Flag<?>> flags) {
        for (Flag<?> flag : flags) {
            if (TABLE.put(flag, status) != null) {
                throw new IllegalStateException("flag range deux fois : " + flag.getName());
            }
        }
    }

    /** Un flag inconnu (ajoute par un autre mod) n'est applique par personne : {@link #PENDING}. */
    public static FlagStatus of(Flag<?> flag) {
        return TABLE.getOrDefault(flag, PENDING);
    }

    /** Vrai si le flag a ete range explicitement. */
    public static boolean isListed(Flag<?> flag) {
        return TABLE.containsKey(flag);
    }
}
