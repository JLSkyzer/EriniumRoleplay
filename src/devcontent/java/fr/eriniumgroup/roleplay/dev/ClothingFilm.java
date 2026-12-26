package fr.eriniumgroup.roleplay.dev;

import static fr.eriniumgroup.roleplay.dev.ScreenDriver.find;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import fr.eriniumgroup.roleplay.character.CharacterConfig;
import fr.eriniumgroup.roleplay.character.appearance.Appearance;
import fr.eriniumgroup.roleplay.character.client.AppearanceStore;
import fr.eriniumgroup.roleplay.character.client.AppearanceTextures;
import fr.eriniumgroup.roleplay.character.client.CharacterClient;
import fr.eriniumgroup.roleplay.character.clothing.Clothes;
import fr.eriniumgroup.roleplay.character.clothing.ClothingCatalog;
import fr.eriniumgroup.roleplay.character.clothing.ClothingFeature;
import fr.eriniumgroup.roleplay.character.clothing.ClothingGroup;
import fr.eriniumgroup.roleplay.character.clothing.ClothingSlot;
import fr.eriniumgroup.roleplay.character.clothing.Worn;
import fr.eriniumgroup.roleplay.character.clothing.client.ClothingScreen;
import fr.eriniumgroup.roleplay.character.clothing.client.ClothingStore;
import fr.eriniumgroup.roleplay.character.clothing.client.ClothingTextures;
import fr.eriniumgroup.roleplay.character.clothing.data.Wardrobe;
import fr.eriniumgroup.roleplay.character.clothing.item.ClothingItem;
import fr.eriniumgroup.roleplay.character.clothing.menu.WardrobeLayout;
import fr.eriniumgroup.roleplay.client.web.mcef.MCEF;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderNameTagEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.glfw.GLFW;

/**
 * La vidéo du lot des vêtements ({@code -Derinium.probe=film-tenues}, lancement {@code runClientFilm}) : la garde-robe
 * (habiller, coloris, refus), des tenues portées qui marchent, la jupe, assis, les chapeaux sur les cheveux, la première
 * personne, les portraits et la vue de face. Une image par tick dans {@code screenshots/film} (20 par seconde), légendes
 * et curseur dessinés par le banc. N'écoute ni la souris ni le clavier de la machine.
 */
@Mod.EventBusSubscriber(modid = "erinium_roleplay", value = Dist.CLIENT)
public final class ClothingFilm extends Scenario {
    private static final Logger LOG = LogManager.getLogger("erinium-film");
    private static final double FLOOR = -60;

    private static ClothingFilm film;
    private static boolean finished;
    private static int menuTicks;

    private CompletableFuture<Void> reload;
    private boolean recording;
    private boolean frameWanted;
    private int frames;
    private String caption = "";
    private String title = "";
    private boolean clean;
    private boolean cursor;
    private ArmorStand eye;
    /** Le joueur marche tout seul vers l'est tant que la caméra n'est pas la sienne. */
    private boolean sideWalk;

    private ClothingFilm() {
        setup();
        inTheHotbar();
        wardrobe();
        outfits();
        skirtsAndSeats();
        hats();
        firstPerson();
        creative();
        portraits();
        ending();
    }

    // ------------------------------------------------------------------------------------------------ préparation

    private void setup() {
        then(1, m -> {
            GLFW.glfwSetWindowSize(m.getWindow().getWindow(), 1280, 720);
            m.options.pauseOnLostFocus = false;
            m.getTutorial().setStep(TutorialSteps.NONE);
            m.options.guiScale().set(3);
            m.options.bobView().set(true);
            m.resizeDisplay();
            m.getLanguageManager().setSelected("fr_fr");
            m.options.languageCode = "fr_fr";
            reload = m.reloadResourcePacks();
        });
        when(20, m -> reload.isDone() && m.getOverlay() == null, m -> {
            CharacterConfig.forceForTests(false);
            PageRegionFlow.createWorld(m);
        });
        when(60, m -> m.level != null && m.player != null && m.screen == null, m -> server(m, server -> {
            ServerLevel level = server.overworld();
            level.setDayTime(5500);
            level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
            level.getGameRules().getRule(GameRules.RULE_SENDCOMMANDFEEDBACK).set(false, server);
            level.setWeatherParameters(200000, 0, false, false);
            street(level);
            ScreenDriver.player(server).teleportTo(level, 0.5, FLOOR, 0.5, -90, 5);
        }));
        then(5, m -> {
            AppearanceStore.put(m.player.getUUID(), ClothingFlow.appearance("f"));
            ScreenDriver.stock(m, List.of("chapeau/beret#0", "haut/tshirt_fusee#0", "haut/tshirt_fusee#2",
                    "pantalon/jean_patte#0", "chaussures/cowboy#0", "chaussures/baskets_montantes#0",
                    "lunettes/vue_rondes#0", "veste/blouson_cuir#0", "sac/sac_a_dos#0", "gilet/salopette_jean#0",
                    "collier/perles#0", "gants/cuir_classique#0"));
            Scenario.server(m, server -> ScreenDriver.player(server).setGameMode(GameType.SURVIVAL));
            m.player.getInventory().selected = 1;
        });
        then(60, m -> {
        });
        textures();
        then(1, m -> {
            new File(m.gameDirectory, "screenshots/film").mkdirs();
            title = "Erinium Roleplay — la garde-robe";
            recording = true;
        });
        then(60, m -> title = "");
    }

    /** Une rue simple : trottoirs, façades et réverbères, assez large pour la caméra de face. */
    private static void street(ServerLevel level) {
        for (int x = -24; x <= 40; x++) {
            for (int z = -9; z <= 9; z++) {
                int side = Math.abs(z);
                Block floor = side <= 2 ? Blocks.SMOOTH_STONE : side <= 5 ? Blocks.POLISHED_ANDESITE : Blocks.STONE_BRICKS;
                level.setBlock(new BlockPos(x, (int) FLOOR - 1, z), floor.defaultBlockState(), 2);
            }
            for (int z : new int[]{-7, 7}) {
                for (int y = 0; y < 6; y++) {
                    boolean window = y >= 1 && y <= 3 && Math.floorMod(x, 4) >= 2;
                    Block wall = Math.floorMod(x, 16) < 8 ? Blocks.TERRACOTTA : Blocks.BRICKS;
                    Block block = window ? Blocks.LIGHT_BLUE_STAINED_GLASS : y == 5 ? Blocks.SMOOTH_SANDSTONE : wall;
                    level.setBlock(new BlockPos(x, (int) FLOOR + y, z), block.defaultBlockState(), 2);
                }
            }
            if (Math.floorMod(x, 8) == 4) {
                for (int z : new int[]{-5, 5}) {
                    for (int y = 0; y < 3; y++) {
                        level.setBlock(new BlockPos(x, (int) FLOOR + y, z), Blocks.IRON_BARS.defaultBlockState(), 2);
                    }
                    level.setBlock(new BlockPos(x, (int) FLOOR + 3, z), Blocks.SEA_LANTERN.defaultBlockState(), 2);
                }
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ la garde-robe

    private void inTheHotbar() {
        then(1, m -> caption = "Les vêtements sont des objets, chacun avec son icône");
        then(70, m -> {
        });
        then(1, m -> {
            ScreenDriver.press(m.options.keyInventory);
            cursor = true;
            ScreenDriver.mouse(m, 300, 200);
            caption = "Un bouton dans l'inventaire (ou la touche V) ouvre la garde-robe";
        });
        when(20, m -> m.screen instanceof InventoryScreen, m -> {
        });
        glide(20, m -> ScreenDriver.wardrobeButton(m.screen).getX() + 10,
                m -> ScreenDriver.wardrobeButton(m.screen).getY() + 9);
        then(30, m -> {
        });
        then(1, m -> ScreenDriver.click(m, ScreenDriver.mouseX(m), ScreenDriver.mouseY(m)));
        when(5, m -> m.screen instanceof ClothingScreen, m -> caption = "22 emplacements, de la tête aux pieds");
        textures();
        then(40, m -> {
        });
    }

    private void wardrobe() {
        // Le béret à la main : son emplacement s'entoure de vert.
        moveTo("chapeau/beret", 0);
        then(8, m -> ScreenDriver.clickSlot(m, find(m, "chapeau/beret", 0)));
        glideToSlot(ClothingSlot.HAT.ordinal(), 14);
        then(14, m -> ScreenDriver.clickSlot(m, ClothingSlot.HAT.ordinal()));
        then(20, m -> caption = "Maj + clic habille d'un coup");
        shift("haut/tshirt_fusee", 0);
        shift("pantalon/jean_patte", 0);
        then(10, m -> caption = "Ce qui ne va pas ensemble est refusé : bottes et jean patte d'éph");
        moveTo("chaussures/cowboy", 0);
        then(10, m -> {
            ClothingStore.clearRefusal();
            ScreenDriver.shiftClick(m, find(m, "chaussures/cowboy", 0));
        });
        then(70, m -> caption = "Maj + clic habille d'un coup");
        shift("chaussures/baskets_montantes", 0);
        shift("veste/blouson_cuir", 0);
        shift("lunettes/vue_rondes", 0);
        shift("collier/perles", 0);
        shift("gants/cuir_classique", 0);
        shift("sac/sac_a_dos", 0);
        textures();
        then(30, m -> caption = "Glisser sur le personnage le fait tourner");
        glide(12, m -> ScreenDriver.previewX(m) - 40, m -> ScreenDriver.previewY(m));
        then(1, m -> m.screen.mouseClicked(ScreenDriver.mouseX(m), ScreenDriver.mouseY(m), 0));
        for (int i = 0; i < 60; i++) {
            then(1, m -> {
                double x = ScreenDriver.mouseX(m) + 4, y = ScreenDriver.mouseY(m);
                ScreenDriver.mouse(m, x, y);
                m.screen.mouseDragged(x, y, 0, 4, 0);
            });
        }
        then(1, m -> m.screen.mouseReleased(ScreenDriver.mouseX(m), ScreenDriver.mouseY(m), 0));
        then(30, m -> caption = "Changer de coloris : poser l'autre par-dessus");
        moveTo("haut/tshirt_fusee", 2);
        then(8, m -> ScreenDriver.clickSlot(m, find(m, "haut/tshirt_fusee", 2)));
        glideToSlot(ClothingSlot.TOP.ordinal(), 14);
        then(10, m -> ScreenDriver.clickSlot(m, ClothingSlot.TOP.ordinal()));
        then(30, m -> {
        });
        glide(12, m -> ScreenDriver.slotX(m, ScreenDriver.emptyInventorySlot(m)),
                m -> ScreenDriver.slotY(m, ScreenDriver.emptyInventorySlot(m)));
        then(5, m -> ScreenDriver.clickSlot(m, ScreenDriver.emptyInventorySlot(m)));
        textures();
        then(30, m -> caption = "La salopette prendrait aussi la place du pantalon : refusé");
        moveTo("gilet/salopette_jean", 0);
        then(8, m -> {
            ClothingStore.clearRefusal();
            ScreenDriver.clickSlot(m, find(m, "gilet/salopette_jean", 0));
        });
        glideToSlot(ClothingSlot.VEST.ordinal(), 14);
        then(10, m -> ScreenDriver.clickSlot(m, ClothingSlot.VEST.ordinal()));
        then(60, m -> {
        });
        glide(12, m -> ScreenDriver.slotX(m, ScreenDriver.emptyInventorySlot(m)),
                m -> ScreenDriver.slotY(m, ScreenDriver.emptyInventorySlot(m)));
        then(5, m -> ScreenDriver.clickSlot(m, ScreenDriver.emptyInventorySlot(m)));
        then(10, m -> caption = "L'infobulle dit la pièce, son coloris, et comment la retirer");
        glideToSlot(ClothingSlot.JACKET.ordinal(), 16);
        then(50, m -> ScreenDriver.shiftClick(m, ClothingSlot.JACKET.ordinal()));
        textures();
        then(40, m -> caption = "Retour à l'inventaire");
        glide(16, m -> ScreenDriver.container(m).getGuiLeft() + WardrobeLayout.RETURN_BUTTON.x() + 8,
                m -> ScreenDriver.container(m).getGuiTop() + WardrobeLayout.RETURN_BUTTON.y() + 8);
        then(30, m -> ScreenDriver.click(m, ScreenDriver.mouseX(m), ScreenDriver.mouseY(m)));
        then(30, m -> {
            m.screen.onClose();
            cursor = false;
            caption = "";
        });
        then(10, m -> {
        });
    }

    private void moveTo(String piece, int variant) {
        glide(12, m -> ScreenDriver.slotX(m, find(m, piece, variant)), m -> ScreenDriver.slotY(m, find(m, piece, variant)));
    }

    private void glideToSlot(int slot, int ticks) {
        glide(ticks, m -> ScreenDriver.slotX(m, slot), m -> ScreenDriver.slotY(m, slot));
    }

    private void shift(String piece, int variant) {
        moveTo(piece, variant);
        then(8, m -> ScreenDriver.shiftClick(m, find(m, piece, variant)));
        then(6, m -> {
        });
    }

    /** Mène la souris jusqu'à un point en {@code ticks} images. La cible est lue au départ. */
    private void glide(int ticks, java.util.function.ToDoubleFunction<Minecraft> x,
                       java.util.function.ToDoubleFunction<Minecraft> y) {
        double[] path = new double[4];
        then(1, m -> {
            path[0] = ScreenDriver.mouseX(m);
            path[1] = ScreenDriver.mouseY(m);
            path[2] = x.applyAsDouble(m);
            path[3] = y.applyAsDouble(m);
        });
        for (int i = 1; i <= ticks; i++) {
            double t = (double) i / ticks;
            double eased = t * t * (3 - 2 * t);
            then(1, m -> ScreenDriver.mouse(m, path[0] + (path[2] - path[0]) * eased,
                    path[1] + (path[3] - path[1]) * eased));
        }
    }

    // ------------------------------------------------------------------------------------------------ les tenues

    private void outfits() {
        then(1, m -> {
            clean = true;
            m.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        });
        String[][] shown = {{"T1", "f"}, {"T5", "f"}, {"T6", "f"}, {"T50", "f"}, {"T15", "f"}};
        for (String[] outfit : shown) {
            dress(outfit[0], outfit[1]);
            then(1, m -> {
                place(m, -6.5, 0.5, -90, 5);
                caption = "Tenue « " + Component.translatable("clothing.erinium_roleplay.outfit." + outfit[0]).getString()
                        + " »";
            });
            then(12, m -> m.options.keyUp.setDown(true));
            then(55, m -> m.options.keyUp.setDown(false));
            then(10, m -> {
            });
        }
    }

    private void skirtsAndSeats() {
        // De côté : la caméra reste, le joueur passe.
        then(1, m -> caption = "La jupe suit les jambes à la marche");
        dress("T13", "f");
        walkPast(-90);
        dress("T6", "f");
        walkPast(-90);
        then(1, m -> {
            m.setCameraEntity(m.player);
            m.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            caption = "Accroupi";
            place(m, 0.5, 0.5, -55, 10);
        });
        then(10, m -> m.options.keyShift.setDown(true));
        then(50, m -> m.options.keyShift.setDown(false));
        then(1, m -> caption = "Assis");
        then(10, m -> server(m, server -> {
            ServerPlayer player = ScreenDriver.player(server);
            Minecart cart = new Minecart(EntityType.MINECART, server.overworld());
            cart.moveTo(0.5, FLOOR, 0.5, -90, 0);
            cart.addTag("banc");
            server.overworld().addFreshEntity(cart);
            player.startRiding(cart, true);
        }));
        then(20, m -> look(m, -55, 10));
        for (int i = 0; i < 50; i++) {
            then(1, m -> look(m, m.player.getYRot() - 1.4f, 10));
        }
        then(10, m -> server(m, server -> {
            ServerPlayer player = ScreenDriver.player(server);
            Entity cart = player.getVehicle();
            player.stopRiding();
            if (cart != null) {
                cart.discard();
            }
        }));
        then(10, m -> {
        });
    }

    /** Une caméra fixe de côté ; le joueur traverse le cadre vers l'est. */
    private void walkPast(float yaw) {
        then(5, m -> {
            m.options.setCameraType(CameraType.FIRST_PERSON);
            place(m, -3.2, 0.5, yaw, 0);
        });
        then(8, m -> {
            eye(m, 0.5, FLOOR + 1.1, -3.6, 0, 6);
            sideWalk = true;
        });
        then(62, m -> sideWalk = false);
    }

    private void hats() {
        then(1, m -> {
            m.options.setCameraType(CameraType.FIRST_PERSON);
            place(m, 0.5, 0.5, 180, 0);
            caption = "Les cheveux passent sous les chapeaux, ou sont coupés à leur bord";
        });
        String[] hats = {"chapeau/beret#0", "chapeau/casquette#0", "chapeau/canotier#0", "chapeau/bonnet_pompon#0",
                "chapeau/haut_de_forme#0"};
        for (String hat : hats) {
            then(1, m -> server(m, server -> wear(ScreenDriver.player(server), "f",
                    List.of("haut/pull_torsades#0", hat))));
            textures();
            then(5, m -> eye(m, 0.5, FLOOR + 1.68, -1.2, 0, 4));
            for (int i = 0; i < 36; i++) {
                float turn = 135 + i * 2.5f;
                then(1, m -> {
                    m.player.setYRot(turn);
                    m.player.yBodyRot = m.player.yBodyRotO = m.player.yHeadRot = m.player.yHeadRotO = turn;
                });
            }
        }
    }

    private void firstPerson() {
        dress("T15", "f");
        then(1, m -> {
            m.setCameraEntity(m.player);
            clean = false;
            caption = "À la première personne : les gants et les manches suivent la tenue";
            place(m, -4.5, 0.5, -90, 25);
            m.player.getInventory().selected = 0;
        });
        textures();
        then(20, m -> m.options.keyUp.setDown(true));
        then(40, m -> m.options.keyUp.setDown(false));
        then(10, m -> m.player.swing(InteractionHand.MAIN_HAND));
        dress("T6", "f");
        then(1, m -> m.options.keyUp.setDown(true));
        then(40, m -> m.options.keyUp.setDown(false));
        // La case 0 reste vide (le bras nu montre la manche) ; les autres portent des vêtements à tenir.
        then(1, m -> {
            caption = "Et les vêtements se tiennent en main";
            server(m, server -> {
                Inventory inventory = ScreenDriver.player(server).getInventory();
                String[] held = {"sac/sac_a_dos", "chapeau/western", "chaussures/cowboy"};
                for (int i = 0; i < held.length; i++) {
                    inventory.setItem(i + 1, ClothingItem.of(held[i], 0));
                }
            });
        });
        for (int i = 1; i < 4; i++) {
            int slot = i;
            then(18, m -> m.player.getInventory().selected = slot);
        }
        then(10, m -> m.player.swing(InteractionHand.MAIN_HAND));
        then(30, m -> m.player.getInventory().selected = 0);
    }

    private void creative() {
        then(1, m -> {
            caption = "En créatif : un onglet par partie du corps, et la recherche";
            server(m, server -> ScreenDriver.player(server).setGameMode(GameType.CREATIVE));
        });
        when(10, m -> m.gameMode.hasInfiniteItems(), m -> ScreenDriver.press(m.options.keyInventory));
        for (ClothingGroup group : ClothingGroup.values()) {
            when(2, m -> m.screen instanceof CreativeModeInventoryScreen, m -> {
                tab(m, ClothingFeature.CREATIVE_TABS.get(group).get());
                cursor = true;
                ScreenDriver.mouse(m, ScreenDriver.slotX(m, 11), ScreenDriver.slotY(m, 11));
            });
            then(30, m -> {
            });
            for (int i = 0; i < 6; i++) {
                then(4, m -> m.screen.mouseScrolled(ScreenDriver.mouseX(m), ScreenDriver.mouseY(m), -1));
            }
        }
        then(5, m -> {
            m.screen.onClose();
            cursor = false;
        });
        then(5, m -> server(m, server -> ScreenDriver.player(server).setGameMode(GameType.SURVIVAL)));
    }

    private void portraits() {
        then(10, m -> {
            caption = "Les portraits montrent la tenue : choix du personnage…";
            CharacterClient.state(selectState().toString());
        });
        then(80, m -> {
        });
        then(5, m -> {
            CharacterClient.state("{\"phase\":\"done\"}");
            caption = "… et carte d'identité";
        });
        then(10, m -> CharacterClient.card(character("Inès", "Valmont", "f", "T6").toString()));
        then(90, m -> {
        });
        then(5, m -> m.setScreen(null));
    }

    private void ending() {
        dress("T13", "f");
        then(1, m -> {
            clean = true;
            caption = "À la seconde personne : la tenue vue de face";
            m.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            place(m, -6.5, 0.5, -90, 0);
        });
        then(15, m -> m.options.keyUp.setDown(true));
        then(65, m -> m.options.keyUp.setDown(false));
        then(20, m -> {
        });
        then(1, m -> title = "Des tenues complètes : 348 pièces, près de 1300 coloris");
        then(60, m -> recording = false);
        then(20, m -> {
        });
    }

    // ------------------------------------------------------------------------------------------------ outils

    private void textures() {
        when(10, m -> !AppearanceTextures.busy() && !ClothingTextures.busy(), m -> {
        });
    }

    private void dress(String outfit, String sex) {
        then(1, m -> server(m, server -> wear(ScreenDriver.player(server), sex,
                ClothingCatalog.get().outfit(outfit).orElseThrow().pieces().stream()
                        .map(w -> w.piece() + "#" + w.variant()).toList())));
        when(10, m -> ClothingStore.of(m.player.getUUID()).containsAll(
                ClothingCatalog.get().outfit(outfit).orElseThrow().pieces()), m -> {
        });
        textures();
    }

    private static void wear(ServerPlayer player, String sex, List<String> pieces) {
        Wardrobe wardrobe = Wardrobe.of(player);
        for (ClothingSlot slot : ClothingSlot.values()) {
            wardrobe.set(slot, ItemStack.EMPTY);
        }
        Clothes.dress(player, sex, pieces);
        player.getInventory().clearContent();
    }

    private static void place(Minecraft m, double x, double z, float yaw, float pitch) {
        look(m, yaw, pitch);
        server(m, server -> ScreenDriver.player(server).teleportTo(server.overworld(), x, FLOOR, z, yaw, pitch));
    }

    private static void look(Minecraft m, float yaw, float pitch) {
        m.player.setYRot(yaw);
        m.player.setXRot(pitch);
        m.player.yBodyRot = m.player.yBodyRotO = m.player.yHeadRot = m.player.yHeadRotO = yaw;
    }

    private void eye(Minecraft m, double x, double y, double z, float yaw, float pitch) {
        if (eye == null || eye.level() != m.level) {
            eye = new ArmorStand(EntityType.ARMOR_STAND, m.level);
        }
        eye.moveTo(x, y - eye.getEyeHeight(), z, yaw, pitch);
        eye.yHeadRot = eye.yHeadRotO = yaw;
        m.setCameraEntity(eye);
    }

    private static void tab(Minecraft m, CreativeModeTab tab) {
        try {
            Method select = CreativeModeInventoryScreen.class.getDeclaredMethod("selectTab", CreativeModeTab.class);
            select.setAccessible(true);
            select.invoke(m.screen, tab);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static JsonObject character(String first, String last, String sex, String outfit) {
        JsonObject json = new JsonObject();
        json.addProperty("id", UUID.nameUUIDFromBytes((first + last).getBytes(StandardCharsets.UTF_8)).toString());
        json.addProperty("first_name", first);
        json.addProperty("last_name", last);
        json.addProperty("birth_date", "1994-03-08");
        json.addProperty("birth_place", "Saint-Étienne");
        json.addProperty("height", 172);
        json.addProperty("number", "CR-000123");
        json.add("appearance", ClothingFlow.appearance(sex).toJson());
        json.add("outfit", Worn.toJson(ClothingCatalog.get().outfit(outfit).orElseThrow().pieces()));
        return json;
    }

    private static JsonObject selectState() {
        JsonObject state = new JsonObject();
        state.addProperty("phase", "select");
        state.addProperty("slots", 3);
        JsonArray characters = new JsonArray();
        characters.add(character("Inès", "Valmont", "f", "T6"));
        characters.add(character("Marc", "Delorme", "m", "T8"));
        characters.add(character("Lina", "Perrin", "f", "T13"));
        state.add("characters", characters);
        return state;
    }

    // ------------------------------------------------------------------------------------------------ dessin du film

    /** Légende : au bas de l'image ; à côté de la garde-robe, dans la marge de gauche. */
    private void overlay(GuiGraphics graphics, Minecraft m) {
        int width = m.getWindow().getGuiScaledWidth(), height = m.getWindow().getGuiScaledHeight();
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 600);
        if (!title.isEmpty()) {
            graphics.fill(0, height / 2 - 24, width, height / 2 + 24, 0xF0101418);
            graphics.pose().pushPose();
            graphics.pose().translate(width / 2f, height / 2f - 7, 0);
            float scale = Math.min(1.6f, (width - 20f) / m.font.width(title));
            graphics.pose().scale(scale, scale, 1);
            graphics.drawCenteredString(m.font, title, 0, 0, 0xFFFFE9A8);
            graphics.pose().popPose();
        } else if (!caption.isEmpty()) {
            boolean beside = m.screen instanceof ClothingScreen;
            int max = beside ? (width - WardrobeLayout.WIDTH) / 2 - 16 : width - 60;
            List<FormattedCharSequence> lines = m.font.split(Component.literal(caption), max);
            int w = lines.stream().mapToInt(m.font::width).max().orElse(0);
            int h = lines.size() * 10;
            int left = beside ? 6 : (width - w) / 2;
            // En bas ; au-dessus de la barre d'action quand le jeu la montre.
            int top = beside ? (height - h) / 2 : height - h - (clean || m.screen != null ? 8 : 52);
            graphics.fill(left - 4, top - 4, left + w + 4, top + h + 2, 0xD0101418);
            int y = top;
            for (FormattedCharSequence line : lines) {
                graphics.drawString(m.font, line, beside ? left : (width - m.font.width(line)) / 2, y, 0xFFFFFFFF);
                y += 10;
            }
        }
        if (cursor && m.screen != null) {
            arrow(graphics, (int) ScreenDriver.mouseX(m), (int) ScreenDriver.mouseY(m));
        }
        graphics.pose().popPose();
    }

    /** Un curseur dessiné : celui du système n'est pas dans l'image. */
    private static void arrow(GuiGraphics g, int x, int y) {
        for (int row = 0; row < 11; row++) {
            int w = row < 8 ? row + 1 : 11 - row + 1;
            g.fill(x, y + row, x + w + 1, y + row + 1, 0xFF000000);
            if (row > 0 && w > 1) {
                g.fill(x + 1, y + row, x + w, y + row + 1, 0xFFFFFFFF);
            }
        }
    }

    private void finish(Minecraft minecraft, String failure) {
        finished = true;
        CharacterConfig.forceForTests(null);
        try {
            Files.writeString(new File(minecraft.gameDirectory, "film.json").toPath(),
                    "{\"verdict\":\"" + (failure == null ? "PASS" : "FAIL") + "\",\"images\":" + frames
                            + (failure == null ? "" : ",\"echec\":\"" + failure.replace('"', '\'') + "\"") + "}",
                    StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOG.error("[film] film.json non écrit", e);
        }
        LOG.info("[film] fini : {} images", frames);
        minecraft.stop();
    }

    // ------------------------------------------------------------------------------------------------ événements

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (!ProbeConfig.film() || event.phase != TickEvent.Phase.END || finished) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (film == null) {
            if (!(minecraft.screen instanceof TitleScreen) || minecraft.getOverlay() != null || !MCEF.isInitialized()) {
                if (++menuTicks > 20 * 240) {
                    finished = true;
                    LOG.error("[film] menu titre jamais atteint");
                    minecraft.stop();
                }
                return;
            }
            film = new ClothingFilm();
        }
        try {
            minecraft.getToasts().clear();
            if (film.sideWalk && minecraft.player != null) {
                // Caméra ailleurs : le jeu n'envoie plus la position ni n'écoute les touches, le banc mène le joueur.
                minecraft.player.setDeltaMovement(0.13, minecraft.player.getDeltaMovement().y, 0);
                minecraft.player.connection.send(new ServerboundMovePlayerPacket.PosRot(minecraft.player.getX(),
                        minecraft.player.getY(), minecraft.player.getZ(), minecraft.player.getYRot(),
                        minecraft.player.getXRot(), minecraft.player.onGround()));
            }
            film.frameWanted = film.recording;
            if (film.tick(minecraft)) {
                film.finish(minecraft, null);
            }
        } catch (Throwable t) {
            LOG.error("[film] échec", t);
            film.finish(minecraft, t.toString());
        }
    }

    /** Une image après chaque tick, au premier rendu qui le suit : la même part de tick à chaque fois. */
    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (film == null || finished || event.phase != TickEvent.Phase.END || !film.frameWanted) {
            return;
        }
        film.frameWanted = false;
        Minecraft minecraft = Minecraft.getInstance();
        Screenshot.grab(minecraft.gameDirectory, "film/" + film.frameName(film.frames++) + ".png",
                minecraft.getMainRenderTarget(), message -> {
                });
    }

    /** Images propres : ni barre d'action, ni viseur, ni chat. */
    @SubscribeEvent
    public static void onOverlay(RenderGuiOverlayEvent.Pre event) {
        if (film != null && film.clean) {
            event.setCanceled(true);
        }
    }

    /** Caméra ailleurs que sur le joueur : le jeu dessinerait quand même sa main par-dessus la vue de côté. */
    @SubscribeEvent
    public static void onHand(RenderHandEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (film != null && (film.clean || minecraft.getCameraEntity() != minecraft.player)) {
            event.setCanceled(true);
        }
    }

    /** Le nom du compte du banc au-dessus de la tête, quand la caméra n'est pas le joueur, masque les chapeaux. */
    @SubscribeEvent
    public static void onNameTag(RenderNameTagEvent event) {
        if (film != null) {
            event.setResult(Event.Result.DENY);
        }
    }

    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Post event) {
        if (film != null && !finished && Minecraft.getInstance().screen == null) {
            film.overlay(event.getGuiGraphics(), Minecraft.getInstance());
        }
    }

    @SubscribeEvent
    public static void onScreen(ScreenEvent.Render.Post event) {
        if (film != null && !finished) {
            film.overlay(event.getGuiGraphics(), Minecraft.getInstance());
        }
    }
}
