package fr.eriniumgroup.roleplay.dev;

import com.sk89q.worldedit.math.BlockVector2;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldguard.protection.managers.RegionManager;
import com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion;
import com.sk89q.worldguard.protection.regions.ProtectedPolygonalRegion;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import com.mojang.blaze3d.platform.InputConstants;
import fr.eriniumgroup.roleplay.protection.ProtectionFeature;
import fr.eriniumgroup.roleplay.protection.client.ClientRegionView;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.glfw.GLFW;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

/**
 * Captures de l'affichage des régions, développement seulement ({@code -Derinium.probe=regions}, lancement
 * {@code runClientRegions}). Crée un monde plat, pose des régions, place le joueur à plusieurs endroits, enregistre
 * une capture à chacun puis ferme le jeu. N'écoute ni la souris ni le clavier de la machine, et le prouve au journal.
 */
@Mod.EventBusSubscriber(modid = "erinium_roleplay", value = Dist.CLIENT)
public final class RegionViewProbe {
    private static final Logger LOG = LogManager.getLogger("erinium-regions");

    /** Une prise : nom du fichier, position, regard, affichage demandé. */
    private record Shot(String name, double x, double y, double z, float yaw, float pitch, boolean shown) {
    }

    // Monde plat : l'herbe est en y = -61, le joueur se tient à -60.
    private static final List<Shot> SHOTS = List.of(
            new Shot("dehors", 10.5, -52, -22.5, 0, 12, true),
            new Shot("dedans", 9.5, -60, 9.5, 135, 0, true),
            new Shot("quartier", 38.5, -60, 38.5, 135, -5, true),
            new Shot("loin", 1_000_000.5, -54, -18.5, 0, 12, true),
            new Shot("mur", 2005.5, -60, -8.5, 0, 0, true),
            new Shot("vide", -5000.5, -60, 0.5, 0, 0, true),
            new Shot("ville", 10_000.5, -60, 0.5, 0, -10, true),
            new Shot("eteint", 10.5, -52, -22.5, 0, 12, false),
            // En dernier : le réglage « Fabuleux » reste actif jusqu'à la fermeture.
            new Shot("fabuleux", 10.5, -52, -22.5, 0, 12, true));

    private static boolean creating;
    private static boolean prepared;
    private static int shot = -1;
    private static int ticks;

    private RegionViewProbe() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (!ProbeConfig.regions() || event.phase != TickEvent.Phase.END || shot >= SHOTS.size()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (!creating) {
            if (minecraft.screen instanceof TitleScreen && minecraft.getOverlay() == null) {
                creating = true;
                createWorld(minecraft);
            }
            return;
        }
        if (minecraft.player == null || minecraft.level == null || minecraft.screen != null) {
            return;
        }
        MinecraftServer server = minecraft.getSingleplayerServer();
        if (!prepared) {
            prepared = true;
            server.execute(() -> prepare(server));
            ticks = 0;
            return;
        }
        ticks++;
        if (shot < 0) {
            if (ticks >= 100) {
                LOG.info("[capture] souris et clavier coupes : {}", ignoresInput(minecraft));
                LOG.info("[capture] touche F7 inscrite dans les reglages : {}", Arrays.stream(minecraft.options.keyMappings)
                        .anyMatch(key -> key.getName().equals("key.erinium_roleplay.regions")
                                && key.getDefaultKey().getValue() == GLFW.GLFW_KEY_F7));
                next(minecraft, server);
            }
            return;
        }
        Shot current = SHOTS.get(shot);
        if (ticks == 20 && current.name().equals("fabuleux")) {
            minecraft.options.graphicsMode().set(GraphicsStatus.FABULOUS);
            minecraft.levelRenderer.allChanged();
        }
        if (ticks == 60) {
            // Après le déplacement : masque puis affiche par la touche, la première liste reçue est celle d'ici.
            ClientRegionView.setShown(false);
            pressKey();
        } else if (ticks == 80 && !current.shown()) {
            pressKey(); // La même touche masque.
        } else if (ticks == 100) {
            // Moins de 60 ticks après la demande : le message au-dessus de la barre est encore là.
            Screenshot.grab(minecraft.gameDirectory, current.name() + ".png", minecraft.getMainRenderTarget(),
                    message -> LOG.info("[capture] {}", current.name()));
        } else if (ticks >= 110) {
            next(minecraft, server);
        }
    }

    /** Le chemin réel de la touche (le clic est compté par le jeu, puis lu au tick suivant), sans le clavier. */
    private static void pressKey() {
        KeyMapping.click(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_F7));
    }

    private static void next(Minecraft minecraft, MinecraftServer server) {
        shot++;
        ticks = 0;
        if (shot >= SHOTS.size()) {
            LOG.info("[capture] fini");
            minecraft.stop();
            return;
        }
        Shot current = SHOTS.get(shot);
        server.execute(() -> {
            ServerPlayer player = server.getPlayerList().getPlayers().get(0);
            player.teleportTo(server.overworld(), current.x(), current.y(), current.z(), current.yaw(),
                    current.pitch());
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        });
    }

    /** Joue un mouvement de souris et la touche d'inventaire comme le ferait la machine : rien ne doit bouger. */
    private static boolean ignoresInput(Minecraft minecraft) {
        long window = minecraft.getWindow().getWindow();
        double before = minecraft.mouseHandler.xpos();
        try {
            Method move = MouseHandler.class.getDeclaredMethod("onMove", long.class, double.class, double.class);
            move.setAccessible(true);
            move.invoke(minecraft.mouseHandler, window, before + 200, 100.0);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        minecraft.keyboardHandler.keyPress(window, GLFW.GLFW_KEY_E, 0, GLFW.GLFW_PRESS, 0);
        return minecraft.mouseHandler.xpos() == before && !minecraft.options.keyInventory.consumeClick()
                && !minecraft.mouseHandler.isMouseGrabbed();
    }

    private static void createWorld(Minecraft minecraft) {
        minecraft.createWorldOpenFlows().createFreshLevel("captures-" + System.currentTimeMillis(),
                new LevelSettings("captures", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(),
                        WorldDataConfiguration.DEFAULT),
                new WorldOptions(2026L, false, false),
                access -> access.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions());
    }

    private static void prepare(MinecraftServer server) {
        server.overworld().setDayTime(6000);
        server.overworld().getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
        RegionManager regions = ProtectionFeature.regions(server.overworld());
        add(regions, cuboid("mairie", 0, -61, 0, 20, -50, 16), 10);
        add(regions, cuboid("bureau", 4, -61, 4, 10, -56, 10), 20);
        add(regions, new ProtectedPolygonalRegion("parc", List.of(BlockVector2.at(-20, 0), BlockVector2.at(-6, 0),
                BlockVector2.at(-6, 10), BlockVector2.at(-14, 16), BlockVector2.at(-20, 10)), -61, -54), 0);
        add(regions, cuboid("quartier", -30, -64, -30, 40, 319, 40), -1);
        add(regions, cuboid("loin", 999_990, -61, 0, 1_000_010, -55, 16), 0);
        // Une ville entière, du fond du monde au ciel : ses parois sont bien au-delà de la distance d'affichage.
        add(regions, cuboid("ville", 9_700, -64, -300, 10_300, 319, 300), -2);
        // Un mur de pierre entre le joueur et la région : traits et nom doivent rester visibles.
        add(regions, cuboid("reserve", 2000, -61, 0, 2010, -55, 8), 5);
        for (int x = 1998; x <= 2013; x++) {
            for (int y = -60; y <= -54; y++) {
                server.overworld().setBlockAndUpdate(new BlockPos(x, y, -4), Blocks.STONE_BRICKS.defaultBlockState());
            }
        }
    }

    private static ProtectedRegion cuboid(String id, int x1, int y1, int z1, int x2, int y2, int z2) {
        return new ProtectedCuboidRegion(id, BlockVector3.at(x1, y1, z1), BlockVector3.at(x2, y2, z2));
    }

    private static void add(RegionManager regions, ProtectedRegion region, int priority) {
        region.setPriority(priority);
        regions.addRegion(region);
    }
}
