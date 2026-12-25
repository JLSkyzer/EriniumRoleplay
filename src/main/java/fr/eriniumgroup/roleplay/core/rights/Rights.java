package fr.eriniumgroup.roleplay.core.rights;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.fml.ModList;

import java.util.Set;

/**
 * Le seul endroit qui répond « ce joueur a-t-il ce droit ? ». Avec erinium_rank_renewed, un nœud défini par un rang ou
 * sur le joueur l'emporte, dans les deux sens ; sinon, et sans le mod, le niveau d'opérateur décide comme avant. La
 * console et les blocs de commande ne sont jamais concernés par les rangs.
 */
public final class Rights {

    private static final String RANKS = "erinium_rank_renewed";

    /** Ce que le mod de rangs sait d'un joueur ; chaque lecture rend {@code fallback} quand rien n'est défini. */
    interface Source {
        boolean flag(ServerPlayer player, String node, boolean fallback);

        int number(ServerPlayer player, String node, int fallback);

        Set<String> groups(ServerPlayer player);
    }

    private static final Source NO_RANKS = new Source() {
        @Override
        public boolean flag(ServerPlayer player, String node, boolean fallback) {
            return fallback;
        }

        @Override
        public int number(ServerPlayer player, String node, int fallback) {
            return fallback;
        }

        @Override
        public Set<String> groups(ServerPlayer player) {
            return Set.of();
        }
    };

    private static Source source = NO_RANKS;

    private Rights() {
    }

    /** Au chargement du mod. {@link RankRights} n'est chargée que si le mod de rangs est là. */
    public static void connect() {
        if (ModList.get().isLoaded(RANKS)) {
            source = RankRights.create();
        }
    }

    public static boolean has(ServerPlayer player, Right right) {
        return source.flag(player, right.node(), player.hasPermissions(right.level()));
    }

    /** Pour le {@code requires} d'une commande. */
    public static boolean allows(CommandSourceStack stack, Right right) {
        boolean byLevel = stack.hasPermission(right.level());
        return stack.getEntity() instanceof ServerPlayer player ? source.flag(player, right.node(), byLevel) : byLevel;
    }

    /** Un nœud construit au vol, ceux de WorldGuard. */
    public static boolean has(ServerPlayer player, String node, boolean fallback) {
        return source.flag(player, Nodes.safe(node), fallback);
    }

    public static int number(ServerPlayer player, String node, int fallback) {
        return source.number(player, node, fallback);
    }

    /** Les identifiants des rangs du joueur : les groupes d'une région ({@code g:vip}). */
    public static Set<String> groups(ServerPlayer player) {
        return source.groups(player);
    }
}
