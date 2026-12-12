package fr.eriniumgroup.roleplay.protection.logic;

import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;

/** Le flag qui gouverne une explosion, selon ce qui l'a provoquee. */
public final class ExplosionFlags {

    public enum ExplosionSource {
        CREEPER,
        GHAST_FIREBALL,
        TNT,
        /** Le wither et ses cranes (le plugin range les cranes avec les boules de feu, a cause des classes Bukkit). */
        WITHER,
        /** Lits, ancres, cristaux de l'End, mods. */
        OTHER
    }

    private ExplosionFlags() {
    }

    public static StateFlag of(ExplosionSource source) {
        return switch (source) {
            case CREEPER -> Flags.CREEPER_EXPLOSION;
            case GHAST_FIREBALL -> Flags.GHAST_FIREBALL;
            case TNT -> Flags.TNT;
            case WITHER -> Flags.WITHER_DAMAGE;
            case OTHER -> Flags.OTHER_EXPLOSION;
        };
    }
}
