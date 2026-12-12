package fr.eriniumgroup.roleplay.protection.platform;

import com.sk89q.minecraft.util.commands.CommandException;
import com.sk89q.worldedit.extension.platform.Actor;
import com.sk89q.worldedit.forge.ForgeAdapter;
import com.sk89q.worldedit.world.World;
import com.sk89q.worldguard.LocalPlayer;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.internal.platform.StringMatcher;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeLocalPlayer;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeWorlds;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Recherche des mondes et des joueurs a partir d'un texte, avec les memes formes que le plugin ({@code #main},
 * {@code #nether}, {@code @nom}, {@code *}). Un monde se designe par sa cle de region.
 */
public final class ForgeStringMatcher implements StringMatcher {

    private static final double NEAR_DISTANCE = 30;

    private final MinecraftServer server;

    public ForgeStringMatcher(MinecraftServer server) {
        this.server = server;
    }

    @Override
    public World matchWorld(Actor sender, String filter) throws CommandException {
        if (filter.startsWith("#")) {
            if (filter.equalsIgnoreCase("#main") || filter.equalsIgnoreCase("#normal")) {
                return ForgeWorlds.world(server.overworld());
            }
            if (filter.equalsIgnoreCase("#nether")) {
                return dimension(Level.NETHER, "No nether world found.");
            }
            if (filter.equalsIgnoreCase("#end")) {
                return dimension(Level.END, "No end world found.");
            }
            if (filter.toLowerCase(Locale.ROOT).startsWith("#player:")) {
                return matchPlayers(sender, filter.substring("#player:".length())).iterator().next().getWorld();
            }
            throw new CommandException("Invalid identifier '" + filter + "'.");
        }
        World world = getWorldByName(filter);
        if (world == null) {
            throw new CommandException("No world by that exact name found.");
        }
        return world;
    }

    private World dimension(net.minecraft.resources.ResourceKey<Level> key, String missing) throws CommandException {
        ServerLevel level = server.getLevel(key);
        if (level == null) {
            throw new CommandException(missing);
        }
        return ForgeWorlds.world(level);
    }

    @Override
    @Nullable
    public World getWorldByName(String worldName) {
        for (ServerLevel level : server.getAllLevels()) {
            if (ForgeWorlds.key(level).equals(worldName)) {
                return ForgeWorlds.world(level);
            }
        }
        return null;
    }

    private List<LocalPlayer> online() {
        List<LocalPlayer> players = new ArrayList<>();
        server.getPlayerList().getPlayers().forEach(player -> players.add(ForgeLocalPlayer.of(player)));
        return players;
    }

    @Override
    public List<LocalPlayer> matchPlayerNames(String filter) {
        String text = filter.toLowerCase(Locale.ROOT);
        List<LocalPlayer> matches = online();
        if (text.length() >= 2 && text.charAt(0) == '@') {
            String exact = text.substring(1);
            matches.removeIf(player -> !player.getName().equalsIgnoreCase(exact));
        } else if (text.length() >= 2 && text.charAt(0) == '*') {
            String part = text.substring(1);
            matches.removeIf(player -> !player.getName().toLowerCase(Locale.ROOT).contains(part));
        } else {
            matches.removeIf(player -> !player.getName().toLowerCase(Locale.ROOT).startsWith(text));
        }
        return matches;
    }

    @Override
    public Iterable<? extends LocalPlayer> matchPlayers(Actor source, String filter) throws CommandException {
        if (filter.equals("*")) {
            return checkPlayerMatch(online());
        }
        if (filter.startsWith("#")) {
            boolean near = filter.equalsIgnoreCase("#near");
            if (!near && !filter.equalsIgnoreCase("#world")) {
                throw new CommandException("Invalid group '" + filter + "'.");
            }
            LocalPlayer sourcePlayer = WorldGuard.getInstance().checkPlayer(source);
            List<LocalPlayer> players = online();
            players.removeIf(player -> !player.getWorld().equals(sourcePlayer.getWorld())
                    || near && player.getLocation().toVector()
                    .distance(sourcePlayer.getLocation().toVector()) > NEAR_DISTANCE);
            return checkPlayerMatch(players);
        }
        return checkPlayerMatch(matchPlayerNames(filter));
    }

    @Override
    public Actor matchPlayerOrConsole(Actor sender, String filter) throws CommandException {
        if (filter.equalsIgnoreCase("#console") || filter.equalsIgnoreCase("*console*") || filter.equals("!")) {
            return ForgeAdapter.adaptCommandSource(server.createCommandSourceStack());
        }
        return matchSinglePlayer(sender, filter);
    }

    @Override
    public String replaceMacros(Actor sender, String message) {
        String result = message.replace("%name%", sender.getName())
                .replace("%id%", sender.getUniqueId().toString())
                .replace("%online%", String.valueOf(server.getPlayerCount()));
        if (sender instanceof LocalPlayer player) {
            result = result.replace("%world%", player.getWorld().getName())
                    .replace("%health%", String.valueOf((int) player.getHealth()));
        }
        return result;
    }
}
