package fr.eriniumgroup.roleplay.protection.logic;

import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.RegionGroup;
import com.sk89q.worldguard.protection.flags.StateFlag;

import java.util.List;

/** Les accès qu'un propriétaire règle lui-même : « les membres seulement » ou « tout le monde », rien d'autre. */
public final class OwnerAccess {
    public static final List<StateFlag> FLAGS = List.of(Flags.ENTRY, Flags.USE, Flags.CHEST_ACCESS);

    public enum Choice {
        /** Refusé aux non-membres. */
        MEMBERS,
        /** Autorisé à tous. */
        EVERYONE,
        /** Rien de posé sur la région. */
        UNSET,
        /** Un réglage du staff : aucune des deux formes. */
        OTHER
    }

    private OwnerAccess() {
    }

    /** Le groupe du refus posé par « les membres seulement ». */
    public static RegionGroup denyGroup() {
        return RegionGroup.NON_MEMBERS;
    }

    /** @param group le groupe posé sur la région, ou {@code null} : celui par défaut du flag. */
    public static Choice choice(StateFlag flag, StateFlag.State value, RegionGroup group) {
        if (value == null) {
            return Choice.UNSET;
        }
        RegionGroup effective = group != null ? group : flag.getRegionGroupFlag().getDefault();
        if (value == StateFlag.State.DENY && effective == denyGroup()) {
            return Choice.MEMBERS;
        }
        // « Autorisé » sans préciser pour qui ouvre bien à tous, même l'entrée : les membres y entraient déjà.
        if (value == StateFlag.State.ALLOW && (group == null || group == RegionGroup.ALL)) {
            return Choice.EVERYONE;
        }
        return Choice.OTHER;
    }

    /** @param deniedElsewhere une autre région, au même endroit, refuse cet accès. */
    public static boolean locked(Choice own, boolean deniedElsewhere) {
        return own == Choice.OTHER || deniedElsewhere;
    }
}
