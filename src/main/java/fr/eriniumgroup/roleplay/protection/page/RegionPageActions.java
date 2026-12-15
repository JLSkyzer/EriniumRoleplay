package fr.eriniumgroup.roleplay.protection.page;

import com.sk89q.worldedit.IncompleteRegionException;
import com.sk89q.worldedit.LocalSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.CuboidRegion;
import com.sk89q.worldedit.regions.Polygonal2DRegion;
import com.sk89q.worldedit.regions.Region;
import com.sk89q.worldedit.util.Location;
import com.sk89q.worldedit.world.World;
import com.sk89q.worldguard.LocalPlayer;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.domains.DefaultDomain;
import com.sk89q.worldguard.protection.FlagValueCalculator;
import com.sk89q.worldguard.protection.flags.Flag;
import com.sk89q.worldguard.protection.flags.FlagContext;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.InvalidFlagFormat;
import com.sk89q.worldguard.protection.flags.RegionGroup;
import com.sk89q.worldguard.protection.flags.RegionGroupFlag;
import com.sk89q.worldguard.protection.flags.StateFlag;
import com.sk89q.worldguard.protection.managers.RegionManager;
import com.sk89q.worldguard.protection.managers.RemovalStrategy;
import com.sk89q.worldguard.protection.regions.GlobalProtectedRegion;
import com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion;
import com.sk89q.worldguard.protection.regions.ProtectedPolygonalRegion;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import fr.eriniumgroup.roleplay.protection.ProtectionFeature;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeLocalPlayer;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeWorlds;
import fr.eriniumgroup.roleplay.protection.logic.FlagStatus;
import fr.eriniumgroup.roleplay.protection.logic.OwnerAccess;
import fr.eriniumgroup.roleplay.protection.logic.OwnerText;
import fr.eriniumgroup.roleplay.protection.logic.PageRequest;
import fr.eriniumgroup.roleplay.protection.logic.PageRules;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.enginehub.squirrelid.Profile;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.Locale;
import java.util.UUID;

/**
 * Applique une demande de la page. Tout est revérifié ici : la page ne décide de rien. Fil du serveur seulement.
 */
public final class RegionPageActions {

    private static final Logger LOG = LogManager.getLogger("erinium-regions");
    private static final String GLOBAL = ProtectedRegion.GLOBAL_REGION;

    /** @param choisie la région que la page doit montrer ensuite, ou {@code null} : inchangé */
    public record Result(boolean ok, String message, @Nullable String choisie) {
    }

    /** Un refus expliqué au joueur. */
    private static final class Refusal extends Exception {
        private Refusal(String message) {
            super(message, null, false, false);
        }
    }

    private RegionPageActions() {
    }

    public static Result apply(ServerPlayer player, PageRequest request) {
        try {
            Result result = run(player, request);
            LOG.info("{} : {} {} {} {}", player.getGameProfile().getName(), request.action(), request.monde(),
                    request.region(), request.args());
            return result;
        } catch (Refusal refusal) {
            return new Result(false, refusal.getMessage(), null);
        } catch (Exception e) {
            LOG.error("Demande de la page en échec : {} {} {}", request.action(), request.monde(), request.region(), e);
            return new Result(false, "L'action a échoué (voir le journal du serveur)", null);
        }
    }

    private static Result run(ServerPlayer player, PageRequest request) throws Exception {
        PageRules.Role role = RegionPageState.role(player);
        ServerLevel level = level(player, request.monde());
        RegionManager regions = ProtectionFeature.regions(level);
        if (regions == null) {
            throw new Refusal("Les régions de ce monde ne sont pas chargées");
        }
        LocalPlayer local = ForgeLocalPlayer.of(player);
        String id = request.region();

        if (request.action() == PageRequest.Action.CREATE) {
            require(PageRules.allowed(role, false, request));
            return create(local, level, regions, request);
        }
        ProtectedRegion region = regions.getRegion(id);
        boolean global = GLOBAL.equalsIgnoreCase(id);
        if (region == null && !global) {
            throw new Refusal("Cette région n'existe plus");
        }
        require(PageRules.allowed(role, region != null && region.isOwner(local), request));
        if (region == null) {
            // __global__ n'existe qu'à partir du premier réglage.
            region = new GlobalProtectedRegion(GLOBAL);
            if (request.action() == PageRequest.Action.FLAG) {
                regions.addRegion(region);
            }
        }
        return switch (request.action()) {
            case REDEFINE -> redefine(local, level, regions, region);
            case DELETE -> delete(regions, region);
            case PRIORITY -> priority(region, request);
            case PARENT -> parent(regions, region, request);
            case ADD_PERSON -> addPerson(player, region, request);
            case REMOVE_PERSON -> removePerson(region, request);
            case FLAG -> flag(local, role, region, request);
            case OWNER_ACCESS -> ownerAccess(role, regions, region, request);
            case TELEPORT -> teleport(local, player, level, region);
            case OPEN, CLOSE, SELECT, CREATE -> throw new Refusal("Demande inattendue");
        };
    }

    private static ServerLevel level(ServerPlayer player, String monde) throws Refusal {
        ServerLevel level = RegionPageState.level(player, monde);
        if (!monde.isEmpty() && !level.dimension().location().equals(ResourceLocation.tryParse(monde))) {
            throw new Refusal("Ce monde n'existe pas");
        }
        return level;
    }

    private static void require(boolean allowed) throws Refusal {
        if (!allowed) {
            throw new Refusal("Vous n'avez pas le droit de faire cela");
        }
    }

    private static void notGlobal(ProtectedRegion region, String message) throws Refusal {
        if (GLOBAL.equals(region.getId())) {
            throw new Refusal(message);
        }
    }

    private static Result create(LocalPlayer local, ServerLevel level, RegionManager regions, PageRequest request)
            throws Exception {
        String id = request.region();
        if (!ProtectedRegion.isValidId(id) || GLOBAL.equalsIgnoreCase(id)) {
            throw new Refusal("Nom refusé : lettres sans accent, chiffres, « _ » et « - » seulement");
        }
        if (regions.hasRegion(id)) {
            throw new Refusal("Une région porte déjà ce nom");
        }
        // Tout est lu avant de poser quoi que ce soit : un refus ne doit rien laisser derrière lui.
        int priority = number(request.args().getOrDefault("priorite", "0"));
        String parentId = request.args().getOrDefault("parent", "");
        ProtectedRegion parent = parentId.isEmpty() ? null : existing(regions, parentId);
        ProtectedRegion region = fromSelection(local, level, id);
        region.setPriority(priority);
        if (parent != null) {
            region.setParent(parent);
        }
        regions.addRegion(region);
        return new Result(true, "Région « " + id + " » créée", id);
    }

    private static Result redefine(LocalPlayer local, ServerLevel level, RegionManager regions, ProtectedRegion region)
            throws Exception {
        notGlobal(region, "La région globale n'a pas de forme");
        ProtectedRegion shaped = fromSelection(local, level, region.getId());
        shaped.copyFrom(region);
        // Remplacer la région rattache ses enfants à la nouvelle.
        regions.addRegion(shaped);
        return new Result(true, "Forme de « " + region.getId() + " » remplacée", region.getId());
    }

    /** La forme de la sélection WorldEdit, comme {@code /rg define}. */
    private static ProtectedRegion fromSelection(LocalPlayer local, ServerLevel level, String id) throws Refusal {
        LocalSession session = WorldEdit.getInstance().getSessionManager().get(local);
        World world = session.getSelectionWorld();
        Refusal none = new Refusal("Sélectionnez d'abord une zone avec WorldEdit");
        if (world == null) {
            throw none;
        }
        if (!world.equals(ForgeWorlds.world(level))) {
            throw new Refusal("Votre sélection WorldEdit est dans un autre monde");
        }
        Region selection;
        try {
            selection = session.getRegionSelector(world).getRegion();
        } catch (IncompleteRegionException e) {
            throw none;
        }
        if (selection instanceof Polygonal2DRegion polygon) {
            return new ProtectedPolygonalRegion(id, polygon.getPoints(), polygon.getMinimumPoint().getY(),
                    polygon.getMaximumPoint().getY());
        }
        if (selection instanceof CuboidRegion) {
            return new ProtectedCuboidRegion(id, selection.getMinimumPoint(), selection.getMaximumPoint());
        }
        throw new Refusal("Seules les sélections en pavé ou en polygone font une région");
    }

    private static Result delete(RegionManager regions, ProtectedRegion region) throws Refusal {
        notGlobal(region, "La région globale ne se supprime pas");
        regions.removeRegion(region.getId(), RemovalStrategy.UNSET_PARENT_IN_CHILDREN);
        return new Result(true, "Région « " + region.getId() + " » supprimée", null);
    }

    private static Result priority(ProtectedRegion region, PageRequest request) throws Refusal {
        notGlobal(region, "La région globale n'a pas de priorité");
        region.setPriority(number(request.args().get("valeur")));
        return new Result(true, "Priorité enregistrée", null);
    }

    private static Result parent(RegionManager regions, ProtectedRegion region, PageRequest request) throws Exception {
        notGlobal(region, "La région globale n'a pas de parente");
        String parentId = request.args().getOrDefault("valeur", "");
        try {
            region.setParent(parentId.isEmpty() ? null : existing(regions, parentId));
        } catch (ProtectedRegion.CircularInheritanceException e) {
            throw new Refusal("Cette parente descend déjà de la région");
        }
        return new Result(true, parentId.isEmpty() ? "Parente retirée" : "Parente enregistrée", null);
    }

    private static ProtectedRegion existing(RegionManager regions, String id) throws Refusal {
        ProtectedRegion region = regions.getRegion(id);
        if (region == null) {
            throw new Refusal("La région « " + id + " » n'existe plus");
        }
        return region;
    }

    private static int number(@Nullable String text) throws Refusal {
        try {
            return Integer.parseInt(String.valueOf(text).trim());
        } catch (NumberFormatException e) {
            throw new Refusal("La priorité est un nombre entier");
        }
    }

    private static DefaultDomain domain(ProtectedRegion region, PageRequest request) throws Refusal {
        String role = request.args().get("role");
        if ("owners".equals(role)) {
            return region.getOwners();
        }
        if ("members".equals(role)) {
            return region.getMembers();
        }
        throw new Refusal("Rôle inconnu");
    }

    private static Result addPerson(ServerPlayer player, ProtectedRegion region, PageRequest request) throws Exception {
        notGlobal(region, "La région globale n'a ni propriétaires ni membres");
        DefaultDomain domain = domain(region, request);
        String name = request.args().getOrDefault("nom", "").trim();
        Profile profile = find(player, name);
        if (profile == null) {
            throw new Refusal("Pseudo inconnu du serveur : la personne doit s'y être connectée");
        }
        if (domain.getUniqueIds().contains(profile.getUniqueId())
                || domain.getPlayers().contains(profile.getName().toLowerCase(Locale.ROOT))) {
            throw new Refusal(profile.getName() + " est déjà dans la liste");
        }
        domain.addPlayer(profile.getUniqueId());
        region.setDirty(true);
        return new Result(true, profile.getName() + " ajouté", null);
    }

    /** Le joueur connecté, ou un pseudo déjà vu par le serveur : aucun appel à Mojang. */
    @Nullable
    private static Profile find(ServerPlayer player, String name) throws IOException, InterruptedException {
        if (name.isEmpty()) {
            return null;
        }
        ServerPlayer online = player.getServer().getPlayerList().getPlayerByName(name);
        if (online != null) {
            return new Profile(online.getUUID(), online.getGameProfile().getName());
        }
        return WorldGuard.getInstance().getProfileService().findByName(name);
    }

    private static Result removePerson(ProtectedRegion region, PageRequest request) throws Refusal {
        DefaultDomain domain = domain(region, request);
        String id = request.args().getOrDefault("id", "");
        int before = domain.size();
        if (id.startsWith("name:")) {
            domain.removePlayer(id.substring("name:".length()));
        } else {
            try {
                domain.removePlayer(UUID.fromString(id));
            } catch (IllegalArgumentException e) {
                throw new Refusal("Personne inconnue");
            }
        }
        if (domain.size() == before) {
            throw new Refusal("Cette personne n'est plus dans la liste");
        }
        region.setDirty(true);
        return new Result(true, "Personne retirée", null);
    }

    private static Result flag(LocalPlayer local, PageRules.Role role, ProtectedRegion region, PageRequest request)
            throws Refusal {
        String name = request.args().getOrDefault("flag", "");
        Flag<?> flag = WorldGuard.getInstance().getFlagRegistry().get(name);
        if (flag == null || FlagStatus.of(flag) != FlagStatus.ENFORCED) {
            throw new Refusal("Ce réglage n'existe pas");
        }
        String value = request.args().get("valeur");
        if (value != null && role == PageRules.Role.OWNER) {
            value = OwnerText.clean(value);
        }
        String group = request.args().get("groupe");
        RegionGroupFlag groupFlag = flag.getRegionGroupFlag();
        // « Pour qui » seul : la valeur posée ne bouge pas (relue puis réécrite, elle pourrait changer).
        if (value == null && group != null) {
            if (region.getFlag(flag) == null) {
                throw new Refusal("Ce réglage n'a pas de valeur");
            }
            RegionGroup alone = regionGroup(groupFlag, group);
            region.setFlag(groupFlag, alone == groupFlag.getDefault() ? null : alone);
            return new Result(true, "Réglage enregistré", null);
        }
        if (value == null || value.isBlank()) {
            region.setFlag(flag, null);
            if (groupFlag != null) {
                region.setFlag(groupFlag, null);
            }
            return new Result(true, "Réglage retiré", null);
        }
        // Le groupe est lu avant de poser la valeur : un refus ne doit rien changer.
        RegionGroup wanted = group == null ? null : regionGroup(groupFlag, group);
        set(local, region, flag, value);
        if (wanted != null) {
            region.setFlag(groupFlag, wanted == groupFlag.getDefault() ? null : wanted);
        }
        return new Result(true, "Réglage enregistré", null);
    }

    /** Le lecteur du flag, celui de {@code /rg flag} : mêmes valeurs acceptées, mêmes messages. */
    private static <V> void set(LocalPlayer local, ProtectedRegion region, Flag<V> flag, String value) throws Refusal {
        try {
            region.setFlag(flag, flag.parseInput(
                    FlagContext.create().setSender(local).setInput(value).setObject("region", region).build()));
        } catch (InvalidFlagFormat e) {
            throw new Refusal(e.getMessage());
        }
    }

    private static RegionGroup regionGroup(@Nullable RegionGroupFlag flag, String name) throws Refusal {
        if (flag != null) {
            for (RegionGroup group : RegionGroup.values()) {
                if (FlagMeta.groupName(group).equals(name)) {
                    return group;
                }
            }
        }
        throw new Refusal("Groupe inconnu");
    }

    private static Result ownerAccess(PageRules.Role role, RegionManager regions, ProtectedRegion region,
                                      PageRequest request) throws Refusal {
        String name = request.args().get("flag");
        StateFlag flag = OwnerAccess.FLAGS.stream().filter(f -> f.getName().equals(name)).findFirst()
                .orElseThrow(() -> new Refusal("Ce réglage n'existe pas"));
        String choice = request.args().getOrDefault("choix", "");
        boolean everyone = "everyone".equals(choice);
        if (!everyone && !"members".equals(choice)) {
            throw new Refusal("Choix inconnu");
        }
        RegionGroupFlag groupFlag = flag.getRegionGroupFlag();
        if (role == PageRules.Role.OWNER) {
            OwnerAccess.Choice current = OwnerAccess.choice(flag, region.getFlag(flag), region.getFlag(groupFlag));
            if (OwnerAccess.locked(current, RegionPageState.deniedElsewhere(regions, region, flag))) {
                throw new Refusal("Verrouillé par le staff");
            }
        }
        if (everyone) {
            region.setFlag(flag, StateFlag.State.ALLOW);
            region.setFlag(groupFlag, null);
        } else {
            region.setFlag(flag, StateFlag.State.DENY);
            region.setFlag(groupFlag,
                    OwnerAccess.denyGroup() == groupFlag.getDefault() ? null : OwnerAccess.denyGroup());
        }
        return new Result(true, "Réglage enregistré", null);
    }

    private static Result teleport(LocalPlayer local, ServerPlayer player, ServerLevel level, ProtectedRegion region)
            throws Refusal {
        notGlobal(region, "La région globale n'a pas d'endroit");
        Location flag = FlagValueCalculator.getEffectiveFlagOf(region, Flags.TELE_LOC, local);
        if (flag != null) {
            local.teleport(flag, "", "Téléportation impossible");
        } else {
            BlockPos spot = freeSpot(level, region);
            if (spot == null) {
                throw new Refusal("Aucune place libre au centre de cette région");
            }
            player.teleportTo(level, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, player.getYRot(),
                    player.getXRot());
        }
        return new Result(true, "Téléportation vers « " + region.getId() + " »", null);
    }

    /** La plus haute place de deux blocs libres sur un bloc plein, dans la colonne centrale de la région. */
    @Nullable
    private static BlockPos freeSpot(ServerLevel level, ProtectedRegion region) {
        BlockVector3 min = region.getMinimumPoint();
        BlockVector3 max = region.getMaximumPoint();
        int x = Math.floorDiv(min.getBlockX() + max.getBlockX(), 2);
        int z = Math.floorDiv(min.getBlockZ() + max.getBlockZ(), 2);
        int top = Math.min(max.getBlockY(), level.getMaxBuildHeight() - 2);
        for (int y = top; y >= Math.max(min.getBlockY(), level.getMinBuildHeight() + 1); y--) {
            BlockPos feet = new BlockPos(x, y, z);
            BlockPos floor = feet.below();
            // Lire le bloc charge le morceau de monde au besoin.
            if (region.contains(x, y, z)
                    && level.getBlockState(floor).isFaceSturdy(level, floor, net.minecraft.core.Direction.UP)
                    && free(level, feet) && free(level, feet.above())) {
                return feet;
            }
        }
        return null;
    }

    private static boolean free(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                && level.getFluidState(pos).isEmpty();
    }
}
