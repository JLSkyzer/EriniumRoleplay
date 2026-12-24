package fr.eriniumgroup.roleplay.dev;

import com.mojang.authlib.GameProfile;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.math.BlockVector2;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.selector.CuboidRegionSelector;
import com.sk89q.worldedit.world.World;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import com.sk89q.worldguard.protection.managers.RegionManager;
import com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion;
import com.sk89q.worldguard.protection.regions.ProtectedPolygonalRegion;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import fr.eriniumgroup.roleplay.client.web.WebScreen;
import fr.eriniumgroup.roleplay.protection.ProtectionFeature;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeLocalPlayer;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeWorlds;
import java.io.File;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.lwjgl.glfw.GLFW;
import org.enginehub.squirrelid.Profile;

/**
 * La page des régions de bout en bout, dans un vrai monde : F6, clics sur la page, frappe au clavier, effets lus sur
 * le serveur. Enregistre aussi les images d'un film (voir {@link Scenario}).
 */
final class PageRegionFlow extends Scenario {

    PageRegionFlow() {
        then(1, m -> {
            GLFW.glfwSetWindowSize(m.getWindow().getWindow(), 1280, 720);
            createWorld(m);
        });
        when(60, m -> m.player != null && m.level != null && m.screen == null, m -> server(m, PageRegionFlow::prepare));
        then(80, m -> {
            new File(m.gameDirectory, "screenshots/film").mkdirs();
            filming = true;
        });
        then(30, m -> pressF6());
        then(60, m -> {
            PageProbe.noter("F6 ouvre la page", m.screen instanceof WebScreen);
            run(m, CURSEUR);
        });
        // Le joueur se tient aussi dans « bureau », prioritaire : la page le choisit d'abord.
        click("[data-region=\"mairie\"]", 30);
        then(30, m -> PageProbe.capturer(m, "general"));
        click("[data-onglet=\"regles\"]", 30);
        click("[data-etat=\"pvp\"][data-v=\"deny\"]", 40);
        check("pvp refuse dans la mairie", server -> region(server, "mairie").getFlag(Flags.PVP) == StateFlag.State.DENY);
        then(20, m -> PageProbe.capturer(m, "regles"));
        click("#flag-greeting", 20);
        type("Bienvenue à la mairie");
        enter(40);
        check("message d'entree saisi au clavier",
                server -> "Bienvenue à la mairie".equals(region(server, "mairie").getFlag(Flags.GREET_MESSAGE)));
        click("[data-onglet=\"personnes\"]", 30);
        click("#ajout-members", 20);
        type("Tibo77");
        enter(40);
        check("membre ajoute", server -> region(server, "mairie").getMembers().contains(TIBO));
        click("#nouvelle", 25);
        type("boulangerie");
        enter(50);
        check("region creee depuis la selection",
                server -> ProtectionFeature.regions(server.overworld()).hasRegion("boulangerie"));
        then(20, m -> PageProbe.capturer(m, "apres-actions"));
        click("[data-onglet=\"general\"]", 30);
        click("[data-region=\"mairie\"]", 30);
        click("[data-action=\"voir\"]", 40);
        then(60, m -> {
            PageProbe.noter("voir en jeu ferme la page", m.screen == null);
            PageProbe.capturer(m, "voir-en-jeu");
        });
        then(60, m -> {
            filming = false;
            server(m, server -> server.getPlayerList().deop(profile(server)));
        });
        then(30, m -> pressF6());
        then(60, m -> run(m, CURSEUR));
        then(30, m -> PageProbe.capturer(m, "proprietaire"));
        then(10, m -> {
            m.screen.onClose();
            server(m, server -> server.getPlayerList().op(profile(server)));
            GLFW.glfwSetWindowSize(m.getWindow().getWindow(), 854, 480);
        });
        then(40, m -> pressF6());
        then(80, m -> PageProbe.capturer(m, "petite"));
        then(20, m -> m.screen.onClose());
    }

    private void type(String text) {
        for (char c : text.toCharArray()) {
            then(2, m -> m.screen.charTyped(c, 0));
        }
    }

    private void enter(int after) {
        then(10, m -> {
            int code = GLFW.glfwGetKeyScancode(GLFW.GLFW_KEY_ENTER);
            m.screen.keyPressed(GLFW.GLFW_KEY_ENTER, code, 0);
            m.screen.keyReleased(GLFW.GLFW_KEY_ENTER, code, 0);
        });
        then(after, m -> {
        });
    }

    private void check(String name, Predicate<MinecraftServer> condition) {
        then(1, m -> server(m, server -> PageProbe.noter(name, safe(() -> condition.test(server)))));
    }

    /* ---- Jeu ---- */

    private static boolean safe(BooleanSupplier condition) {
        try {
            return condition.getAsBoolean();
        } catch (RuntimeException e) {
            return false;
        }
    }

    static void createWorld(Minecraft minecraft) {
        if (!(minecraft.screen instanceof TitleScreen)) {
            minecraft.setScreen(new TitleScreen());
        }
        minecraft.createWorldOpenFlows().createFreshLevel("page-" + System.currentTimeMillis(),
                new LevelSettings("page", GameType.CREATIVE, false, Difficulty.PEACEFUL, false, new GameRules(),
                        WorldDataConfiguration.DEFAULT),
                new WorldOptions(2026L, false, false),
                access -> access.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions());
    }

    private static final UUID MAYA = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final UUID TIBO = UUID.fromString("00000000-0000-4000-8000-000000000002");

    private static GameProfile profile(MinecraftServer server) {
        return server.getPlayerList().getPlayers().get(0).getGameProfile();
    }

    private static ProtectedRegion region(MinecraftServer server, String id) {
        return ProtectionFeature.regions(server.overworld()).getRegion(id);
    }

    static void prepare(MinecraftServer server) {
        server.overworld().setDayTime(6000);
        server.overworld().getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
        ServerPlayer player = server.getPlayerList().getPlayers().get(0);
        server.getPlayerList().op(player.getGameProfile());
        player.teleportTo(server.overworld(), 9.5, -60, 9.5, 135, 0);
        WorldGuard.getInstance().getProfileCache().put(new Profile(MAYA, "MayaK"));
        WorldGuard.getInstance().getProfileCache().put(new Profile(TIBO, "Tibo77"));
        server.getProfileCache().add(new GameProfile(TIBO, "Tibo77"));

        RegionManager regions = ProtectionFeature.regions(server.overworld());
        ProtectedRegion ville = add(regions, cuboid("ville", -60, -64, -50, 80, 319, 70), -2);
        ProtectedRegion mairie = add(regions, cuboid("mairie", 0, -61, 0, 20, -50, 16), 10);
        ProtectedRegion bureau = add(regions, cuboid("bureau", 4, -61, 4, 10, -56, 10), 20);
        ProtectedRegion parc = add(regions, new ProtectedPolygonalRegion("parc", List.of(BlockVector2.at(-30, 0),
                BlockVector2.at(-12, -4), BlockVector2.at(-6, 12), BlockVector2.at(-16, 22), BlockVector2.at(-32, 16)),
                -61, -54), 0);
        ProtectedRegion appartement = add(regions, cuboid("appartement-12", 35, -61, -10, 52, -55, 8), 15);
        try {
            mairie.setParent(ville);
            bureau.setParent(mairie);
            parc.setParent(ville);
            appartement.setParent(ville);
        } catch (ProtectedRegion.CircularInheritanceException e) {
            throw new IllegalStateException(e);
        }
        ville.setFlag(Flags.TNT, StateFlag.State.DENY);
        mairie.getOwners().addPlayer(MAYA);
        appartement.getOwners().addPlayer(player.getUUID());

        World world = ForgeWorlds.world(server.overworld());
        WorldEdit.getInstance().getSessionManager().get(ForgeLocalPlayer.of(player)).setRegionSelector(world,
                new CuboidRegionSelector(world, BlockVector3.at(-10, -61, 30), BlockVector3.at(6, -54, 44)));
    }

    private static ProtectedRegion cuboid(String id, int x1, int y1, int z1, int x2, int y2, int z2) {
        return new ProtectedCuboidRegion(id, BlockVector3.at(x1, y1, z1), BlockVector3.at(x2, y2, z2));
    }

    private static ProtectedRegion add(RegionManager regions, ProtectedRegion region, int priority) {
        region.setPriority(priority);
        regions.addRegion(region);
        return region;
    }
}
