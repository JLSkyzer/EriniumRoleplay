package fr.eriniumgroup.roleplay.protection.page;

import com.sk89q.worldedit.registry.Registry;
import com.sk89q.worldedit.util.Location;
import com.sk89q.worldedit.world.gamemode.GameModes;
import com.sk89q.worldedit.world.weather.WeatherTypes;
import com.sk89q.worldguard.protection.flags.BooleanFlag;
import com.sk89q.worldguard.protection.flags.Flag;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.LocationFlag;
import com.sk89q.worldguard.protection.flags.NumberFlag;
import com.sk89q.worldguard.protection.flags.RegionGroup;
import com.sk89q.worldguard.protection.flags.RegistryFlag;
import com.sk89q.worldguard.protection.flags.SetFlag;
import com.sk89q.worldguard.protection.flags.StateFlag;
import fr.eriniumgroup.roleplay.protection.logic.FlagStatus;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

/** Ce que la page doit savoir d'un flag pour proposer le bon réglage. Les noms français sont dans la page. */
public final class FlagMeta {

    /**
     * @param type         {@code state, boolean, text, number, set, choice, location}
     * @param groupeDefaut {@code all, members, owners, nonmembers, nonowners}, ou {@code null} sans groupe
     * @param choix        les valeurs possibles, pour le type {@code choice} seulement
     */
    public record Entry(String id, String type, String groupeDefaut, List<String> choix) {
    }

    private FlagMeta() {
    }

    public static Entry of(Flag<?> flag) {
        String type;
        List<String> choix = List.of();
        if (flag instanceof StateFlag) {
            type = "state";
        } else if (flag instanceof BooleanFlag) {
            type = "boolean";
        } else if (flag instanceof NumberFlag) {
            type = "number";
        } else if (flag instanceof SetFlag) {
            type = "set";
        } else if (flag instanceof LocationFlag) {
            type = "location";
        } else if (flag instanceof RegistryFlag<?> registry) {
            type = "choice";
            choix = keys(registry.getRegistry());
        } else {
            type = "text";
        }
        RegionGroup group = flag.getRegionGroupFlag() == null ? null : flag.getRegionGroupFlag().getDefault();
        return new Entry(flag.getName(), type, group == null ? null : groupName(group), choix);
    }

    /** Les flags qui agissent : ceux que la page propose. */
    public static List<Entry> applied() {
        List<Entry> entries = new ArrayList<>();
        for (Field field : Flags.class.getFields()) {
            if (Modifier.isStatic(field.getModifiers()) && Flag.class.isAssignableFrom(field.getType())) {
                Flag<?> flag;
                try {
                    flag = (Flag<?>) field.get(null);
                } catch (IllegalAccessException e) {
                    throw new IllegalStateException(e);
                }
                if (FlagStatus.of(flag) == FlagStatus.ENFORCED) {
                    entries.add(of(flag));
                }
            }
        }
        return entries;
    }

    /** La valeur d'un flag telle que la page l'affiche, et telle qu'elle peut la renvoyer au lecteur du flag. */
    @SuppressWarnings("unchecked")
    public static String text(Flag<?> flag, Object value) {
        if (value instanceof Location location) {
            return location.getBlockX() + " " + location.getBlockY() + " " + location.getBlockZ();
        }
        Object raw = ((Flag<Object>) flag).marshal(value);
        if (raw instanceof Collection<?> values) {
            return values.stream().map(String::valueOf).sorted().collect(Collectors.joining(","));
        }
        return String.valueOf(raw);
    }

    /** Le nom d'un groupe tel que la page et ses demandes l'écrivent. */
    public static String groupName(RegionGroup group) {
        return switch (group) {
            case ALL -> "all";
            case MEMBERS -> "members";
            case OWNERS -> "owners";
            case NON_MEMBERS -> "nonmembers";
            case NON_OWNERS -> "nonowners";
            case NONE -> "none";
        };
    }

    private static List<String> keys(Registry<?> registry) {
        // Ces registres ne se remplissent qu'au chargement des classes qui les déclarent.
        GameModes.get("survival");
        WeatherTypes.get("clear");
        return registry.keySet().stream().sorted().toList();
    }
}
