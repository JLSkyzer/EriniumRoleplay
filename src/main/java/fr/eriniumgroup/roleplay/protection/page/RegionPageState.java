package fr.eriniumgroup.roleplay.protection.page;

import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldguard.LocalPlayer;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.domains.DefaultDomain;
import com.sk89q.worldguard.protection.flags.Flag;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.RegionGroup;
import com.sk89q.worldguard.protection.flags.RegionGroupFlag;
import com.sk89q.worldguard.protection.flags.StateFlag;
import com.sk89q.worldguard.protection.managers.RegionManager;
import com.sk89q.worldguard.protection.regions.GlobalProtectedRegion;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import fr.eriniumgroup.roleplay.core.rights.Right;
import fr.eriniumgroup.roleplay.core.rights.Rights;
import fr.eriniumgroup.roleplay.protection.ProtectionFeature;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeLocalPlayer;
import fr.eriniumgroup.roleplay.protection.logic.FlagStatus;
import fr.eriniumgroup.roleplay.protection.logic.OwnerAccess;
import fr.eriniumgroup.roleplay.protection.logic.PageRules;
import fr.eriniumgroup.roleplay.protection.logic.RegionShape;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.enginehub.squirrelid.Profile;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import javax.annotation.Nullable;

/** Ce que la page des régions reçoit : seulement ce que le joueur a le droit de voir, et de taille bornée. */
public final class RegionPageState {

    public static final int MAX_REGIONS = 1000;
    public static final int MAX_BYTES = 900_000;
    private static final String GLOBAL = ProtectedRegion.GLOBAL_REGION;

    private RegionPageState() {
    }

    public static PageRules.Role role(ServerPlayer player) {
        return Rights.has(player, Right.REGION_STAFF) ? PageRules.Role.STAFF : PageRules.Role.OWNER;
    }

    /** Le monde d'un identifiant de dimension ; inconnu ou nul : celui du joueur. */
    public static ServerLevel level(ServerPlayer player, @Nullable String monde) {
        ResourceLocation id = monde == null || monde.isEmpty() ? null : ResourceLocation.tryParse(monde);
        ServerLevel level = id == null ? null
                : player.getServer().getLevel(ResourceKey.<Level>create(Registries.DIMENSION, id));
        return level == null ? player.serverLevel() : level;
    }

    /**
     * @param choisie   la région dont la page montre le détail ; ignorée si le joueur n'a pas à la voir
     * @param catalogue joindre la description des flags (une fois par ouverture de la page)
     */
    public static JsonObject build(ServerPlayer player, @Nullable String monde, @Nullable String choisie,
                                   boolean catalogue) {
        ServerLevel level = level(player, monde);
        boolean staff = role(player) == PageRules.Role.STAFF;
        LocalPlayer local = ForgeLocalPlayer.of(player);
        RegionManager manager = ProtectionFeature.regions(level);

        List<ProtectedRegion> visible = new ArrayList<>();
        ProtectedRegion global = null;
        if (manager != null) {
            if (staff) {
                // En tête, même si rien n'y a encore été réglé.
                global = manager.getRegion(GLOBAL);
                if (global == null) {
                    global = new GlobalProtectedRegion(GLOBAL);
                }
            }
            for (ProtectedRegion region : manager.getRegions().values()) {
                if (!GLOBAL.equals(region.getId()) && (staff || region.isOwner(local))) {
                    visible.add(region);
                }
            }
        }
        boolean samePlace = level == player.serverLevel();
        visible.sort(Comparator.<ProtectedRegion>comparingInt(r -> samePlace ? distance(r, player) : 0)
                .thenComparing(ProtectedRegion::getId));

        ProtectedRegion chosen = null;
        if (choisie != null) {
            if (global != null && GLOBAL.equals(choisie)) {
                chosen = global;
            } else {
                chosen = visible.stream().filter(r -> r.getId().equalsIgnoreCase(choisie)).findFirst().orElse(null);
            }
        }

        JsonObject state = new JsonObject();
        state.addProperty("t", "etat");
        state.addProperty("role", staff ? "staff" : "owner");
        state.addProperty("monde", level.dimension().location().toString());
        JsonArray worlds = new JsonArray();
        player.getServer().getAllLevels().forEach(l -> worlds.add(l.dimension().location().toString()));
        state.add("mondes", worlds);
        state.add("moi", pair(player.getBlockX(), player.getBlockZ()));
        state.add("choisie", chosen == null ? JsonNull.INSTANCE : chosen(manager, chosen, staff));
        if (catalogue) {
            state.add("flags", catalogue());
        }
        JsonArray regions = new JsonArray();
        state.add("regions", regions);
        state.addProperty("manquantes", 0);

        // La région choisie reste envoyée, si loin soit-elle : la page en montre la fiche.
        int left = visible.size();
        int size = bytes(state);
        List<ProtectedRegion> first = new ArrayList<>();
        if (global != null) {
            first.add(global);
        }
        if (chosen != null && chosen != global) {
            first.add(chosen);
            left--;
        }
        for (ProtectedRegion region : first) {
            JsonObject json = summary(player, level, region);
            size += bytes(json) + 1;
            regions.add(json);
        }
        int sent = chosen != null && chosen != global ? 1 : 0;
        for (ProtectedRegion region : visible) {
            if (region == chosen) {
                continue;
            }
            if (sent >= MAX_REGIONS) {
                break;
            }
            JsonObject json = summary(player, level, region);
            int length = bytes(json) + 1;
            // Une marge pour le compte des manquantes, qui peut gagner quelques chiffres.
            if (size + length > MAX_BYTES - 16) {
                break;
            }
            size += length;
            regions.add(json);
            sent++;
            left--;
        }
        state.addProperty("manquantes", left);
        return state;
    }

    private static JsonObject summary(ServerPlayer player, ServerLevel level, ProtectedRegion region) {
        JsonObject json = new JsonObject();
        json.addProperty("id", region.getId());
        json.addProperty("priorite", region.getPriority());
        json.addProperty("parent", region.getParent() == null ? "" : region.getParent().getId());
        RegionShape shape = RegionShape.of(region);
        JsonArray points = new JsonArray();
        if (shape != null) {
            shape.footprint().forEach(p -> points.add(pair(p.x(), p.z())));
        }
        boolean samePlace = level == player.serverLevel();
        json.addProperty("forme", shape == null ? "global" : shape.kind().name().toLowerCase(java.util.Locale.ROOT));
        json.add("points", points);
        json.add("y", shape == null ? new JsonArray() : pair(shape.minY(), shape.maxY()));
        json.addProperty("ici", samePlace && shape != null
                && shape.contains(player.getX(), player.getY(), player.getZ()));
        json.addProperty("distance", shape == null ? 0 : samePlace ? distance(region, player) : -1);
        json.add("proprios", people(player.getServer(), region.getOwners()));
        json.add("membres", people(player.getServer(), region.getMembers()));
        TreeSet<String> groups = new TreeSet<>(region.getOwners().getGroups());
        groups.addAll(region.getMembers().getGroups());
        JsonArray groupArray = new JsonArray();
        groups.forEach(groupArray::add);
        json.add("groupes", groupArray);
        json.addProperty("regles", region.getFlags().keySet().stream()
                .filter(flag -> !(flag instanceof RegionGroupFlag)).count());
        return json;
    }

    /** Distance au sol, en blocs, du joueur au rectangle qui entoure la région. */
    private static int distance(ProtectedRegion region, ServerPlayer player) {
        if (!region.isPhysicalArea()) {
            return 0;
        }
        BlockVector3 min = region.getMinimumPoint();
        BlockVector3 max = region.getMaximumPoint();
        double dx = Math.max(0, Math.max(min.getBlockX() - player.getX(), player.getX() - (max.getBlockX() + 1)));
        double dz = Math.max(0, Math.max(min.getBlockZ() - player.getZ(), player.getZ() - (max.getBlockZ() + 1)));
        return (int) Math.round(Math.hypot(dx, dz));
    }

    private static JsonArray people(MinecraftServer server, DefaultDomain domain) {
        List<JsonObject> people = new ArrayList<>();
        for (UUID id : domain.getUniqueIds()) {
            people.add(person(id.toString(), name(server, id)));
        }
        for (String name : domain.getPlayers()) {
            people.add(person("name:" + name, name));
        }
        people.sort(Comparator.comparing((JsonObject p) -> p.get("nom").getAsString(), String.CASE_INSENSITIVE_ORDER));
        JsonArray array = new JsonArray();
        people.forEach(array::add);
        return array;
    }

    private static JsonObject person(String id, String name) {
        JsonObject person = new JsonObject();
        person.addProperty("id", id);
        person.addProperty("nom", name);
        return person;
    }

    /** Sans aller sur le réseau : un joueur inconnu du serveur garde son identifiant. */
    private static String name(MinecraftServer server, UUID id) {
        ServerPlayer online = server.getPlayerList().getPlayer(id);
        if (online != null) {
            return online.getGameProfile().getName();
        }
        Profile known = WorldGuard.getInstance().getProfileCache().getIfPresent(id);
        if (known != null) {
            return known.getName();
        }
        return server.getProfileCache() == null ? id.toString()
                : server.getProfileCache().get(id).map(GameProfile::getName).orElse(id.toString());
    }

    private static JsonObject chosen(RegionManager manager, ProtectedRegion region, boolean staff) {
        JsonObject json = new JsonObject();
        json.addProperty("id", region.getId());
        JsonObject rules = new JsonObject();
        for (Flag<?> flag : flagsOf(region)) {
            if (flag instanceof RegionGroupFlag || FlagStatus.of(flag) != FlagStatus.ENFORCED
                    || !staff && flag != Flags.GREET_MESSAGE && flag != Flags.FAREWELL_MESSAGE) {
                continue;
            }
            JsonObject rule = new JsonObject();
            Object own = region.getFlag(flag);
            if (own != null) {
                rule.addProperty("v", FlagMeta.text(flag, own));
                RegionGroup group = group(region, flag);
                if (group != null) {
                    rule.addProperty("groupe", FlagMeta.groupName(group));
                }
            }
            ProtectedRegion from = inheritedFrom(region, flag);
            if (from != null) {
                JsonObject inherited = new JsonObject();
                inherited.addProperty("de", from.getId());
                inherited.addProperty("v", FlagMeta.text(flag, from.getFlag(flag)));
                rule.add("herite", inherited);
            }
            if (rule.size() > 0) {
                rules.add(flag.getName(), rule);
            }
        }
        json.add("regles", rules);
        if (!staff) {
            JsonObject access = new JsonObject();
            for (StateFlag flag : OwnerAccess.FLAGS) {
                access.add(flag.getName(), access(manager, region, flag));
            }
            json.add("acces", access);
        }
        return json;
    }

    /** Les flags posés sur la région ou sur une de ses parentes. */
    private static Collection<Flag<?>> flagsOf(ProtectedRegion region) {
        Map<String, Flag<?>> flags = new java.util.TreeMap<>();
        for (ProtectedRegion current = region; current != null; current = current.getParent()) {
            current.getFlags().keySet().forEach(flag -> flags.put(flag.getName(), flag));
        }
        return flags.values();
    }

    @Nullable
    private static ProtectedRegion inheritedFrom(ProtectedRegion region, Flag<?> flag) {
        for (ProtectedRegion parent = region.getParent(); parent != null; parent = parent.getParent()) {
            if (parent.getFlag(flag) != null) {
                return parent;
            }
        }
        return null;
    }

    @Nullable
    private static RegionGroup group(ProtectedRegion region, Flag<?> flag) {
        return flag.getRegionGroupFlag() == null ? null : region.getFlag(flag.getRegionGroupFlag());
    }

    private static JsonObject access(RegionManager manager, ProtectedRegion region, StateFlag flag) {
        OwnerAccess.Choice own = OwnerAccess.choice(flag, region.getFlag(flag), group(region, flag));
        boolean deniedElsewhere = deniedElsewhere(manager, region, flag);
        StateFlag.State shown = region.getFlag(flag);
        OwnerAccess.Choice choice = own;
        if (own == OwnerAccess.Choice.UNSET) {
            ProtectedRegion from = inheritedFrom(region, flag);
            if (from != null) {
                shown = from.getFlag(flag);
                choice = OwnerAccess.choice(flag, shown, group(from, flag));
            } else if (deniedElsewhere) {
                choice = OwnerAccess.Choice.MEMBERS;
            } else {
                // Sans rien de posé : entrer est permis à tous, se servir des portes et des coffres aux membres.
                choice = flag == Flags.ENTRY ? OwnerAccess.Choice.EVERYONE : OwnerAccess.Choice.MEMBERS;
            }
        }
        if (choice == OwnerAccess.Choice.OTHER || choice == OwnerAccess.Choice.UNSET) {
            choice = shown == StateFlag.State.ALLOW ? OwnerAccess.Choice.EVERYONE : OwnerAccess.Choice.MEMBERS;
        }
        JsonObject json = new JsonObject();
        json.addProperty("choix", choice == OwnerAccess.Choice.EVERYONE ? "everyone" : "members");
        json.addProperty("verrou", OwnerAccess.locked(own, deniedElsewhere));
        return json;
    }

    /**
     * Un refus de cet accès posé ailleurs au même endroit : une parente, {@code __global__}, ou une région qui
     * recouvre celle-ci sans passer devant elle ni en descendre. « Tout le monde » le lèverait.
     */
    public static boolean deniedElsewhere(RegionManager manager, ProtectedRegion region, StateFlag flag) {
        for (ProtectedRegion parent = region.getParent(); parent != null; parent = parent.getParent()) {
            if (parent.getFlag(flag) == StateFlag.State.DENY) {
                return true;
            }
        }
        ProtectedRegion global = manager.getRegion(GLOBAL);
        if (global != null && global != region && global.getFlag(flag) == StateFlag.State.DENY) {
            return true;
        }
        List<ProtectedRegion> candidates = manager.getRegions().values().stream()
                .filter(other -> other != region && other.getPriority() <= region.getPriority()
                        && other.getFlag(flag) == StateFlag.State.DENY && !descends(other, region))
                .collect(Collectors.toList());
        return !candidates.isEmpty() && region.isPhysicalArea() && !region.getIntersectingRegions(candidates).isEmpty();
    }

    private static boolean descends(ProtectedRegion region, ProtectedRegion ancestor) {
        for (ProtectedRegion parent = region.getParent(); parent != null; parent = parent.getParent()) {
            if (parent == ancestor) {
                return true;
            }
        }
        return false;
    }

    private static JsonArray catalogue() {
        JsonArray flags = new JsonArray();
        for (FlagMeta.Entry entry : FlagMeta.applied()) {
            JsonObject json = new JsonObject();
            json.addProperty("id", entry.id());
            json.addProperty("type", entry.type());
            json.addProperty("groupeDefaut", entry.groupeDefaut());
            if (!entry.choix().isEmpty()) {
                JsonArray choices = new JsonArray();
                entry.choix().forEach(choices::add);
                json.add("choix", choices);
            }
            flags.add(json);
        }
        return flags;
    }

    private static JsonArray pair(int a, int b) {
        JsonArray pair = new JsonArray(2);
        pair.add(a);
        pair.add(b);
        return pair;
    }

    private static int bytes(JsonObject json) {
        return json.toString().getBytes(StandardCharsets.UTF_8).length;
    }
}
