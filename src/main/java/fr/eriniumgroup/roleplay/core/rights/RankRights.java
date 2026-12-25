package fr.eriniumgroup.roleplay.core.rights;

import fr.eriniumgroup.api.PermissionKey;
import fr.eriniumgroup.api.PermissionKeys;
import fr.eriniumgroup.api.RankAPI;
import fr.eriniumgroup.api.RankInfo;
import net.minecraft.server.level.ServerPlayer;

import java.util.Set;
import java.util.stream.Collectors;

/** La seule classe qui connaît erinium_rank_renewed : elle n'est chargée que s'il est installé (voir Rights). */
final class RankRights implements Rights.Source {

    static Rights.Source create() {
        // Déclarés pour l'autocomplétion de /rank.
        for (Right right : Right.values()) {
            PermissionKeys.register(PermissionKey.bool(right.node(), false));
        }
        PermissionKeys.register(PermissionKey.integer(Right.CHARACTER_SLOTS, 1));
        return new RankRights();
    }

    @Override
    public boolean flag(ServerPlayer player, String node, boolean fallback) {
        return RankAPI.hasPermission(player, node, fallback);
    }

    @Override
    public int number(ServerPlayer player, String node, int fallback) {
        return RankAPI.get(player, PermissionKey.integer(node, fallback));
    }

    @Override
    public Set<String> groups(ServerPlayer player) {
        return RankAPI.getRanks(player).stream().map(RankInfo::id).collect(Collectors.toSet());
    }
}
