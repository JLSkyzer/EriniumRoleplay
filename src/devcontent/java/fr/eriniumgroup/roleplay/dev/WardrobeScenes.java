package fr.eriniumgroup.roleplay.dev;

import static fr.eriniumgroup.roleplay.dev.ScreenDriver.clickSlot;
import static fr.eriniumgroup.roleplay.dev.ScreenDriver.find;
import static fr.eriniumgroup.roleplay.dev.ScreenDriver.shiftClick;
import static fr.eriniumgroup.roleplay.dev.ScreenDriver.worn;

import fr.eriniumgroup.roleplay.character.client.AppearanceStore;
import fr.eriniumgroup.roleplay.character.clothing.ClothingCatalog;
import fr.eriniumgroup.roleplay.character.clothing.ClothingFeature;
import fr.eriniumgroup.roleplay.character.clothing.ClothingGroup;
import fr.eriniumgroup.roleplay.character.clothing.ClothingSlot;
import fr.eriniumgroup.roleplay.character.clothing.Worn;
import fr.eriniumgroup.roleplay.character.clothing.client.ClothingScreen;
import fr.eriniumgroup.roleplay.character.clothing.client.ClothingStore;
import fr.eriniumgroup.roleplay.character.clothing.item.ClothingItem;
import fr.eriniumgroup.roleplay.character.clothing.menu.WardrobeLayout;
import java.lang.reflect.Method;
import java.util.List;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.GameType;
import net.minecraftforge.client.ForgeHooksClient;
import org.lwjgl.glfw.GLFW;

/**
 * La garde-robe, ses boutons et ses objets avec un vrai client : ouverte par le bouton de l'inventaire et par la touche V,
 * habillée et déshabillée à la souris, un refus, une petite fenêtre, le créatif, l'objet en main et au sol.
 */
final class WardrobeScenes {

    /** Barre : 0 à 8 ; puis la première ligne du sac. */
    static final List<String> STOCK = List.of("chapeau/feutre#0", "haut/tshirt_fusee#0", "haut/tshirt_fusee#1",
            "pantalon/jean_patte#0", "chaussures/cowboy#0", "chaussures/baskets_toile#0", "lunettes/vue_rondes#0",
            "veste/blouson_cuir#0", "sac/sac_a_dos#0", "gilet/salopette_jean#0", "collier/perles#0",
            "gants/cuir_classique#0", "haut/robe_pull#0");

    private final ClothingFlow flow;

    private WardrobeScenes(ClothingFlow flow) {
        this.flow = flow;
    }

    static void add(ClothingFlow flow) {
        new WardrobeScenes(flow).scenes();
    }

    private void scenes() {
        flow.then(5, m -> {
            m.setCameraEntity(m.player);
            m.options.hideGui = false;
            m.options.fov().set(70);
            AppearanceStore.put(m.player.getUUID(), ClothingFlow.appearance("f"));
            Scenario.server(m, server -> {
                ServerPlayer player = ScreenDriver.player(server);
                player.setGameMode(GameType.SURVIVAL);
                player.teleportTo(server.overworld(), 0.5, -60, -3, 0, 10);
            });
            ScreenDriver.stock(m, STOCK);
        });
        flow.when(20, m -> ScreenDriver.is(m.player.getInventory().getItem(12), "haut/robe_pull", 0), m -> {
        });
        inventoryButton();
        dressing();
        returnAndKey();
        smallWindow();
        creative();
        items();
    }

    // ------------------------------------------------------------------------------------------------ ouvrir

    private void inventoryButton() {
        flow.then(5, m -> ScreenDriver.press(m.options.keyInventory));
        flow.when(10, m -> m.screen instanceof InventoryScreen, m -> {
            AbstractWidget button = ScreenDriver.wardrobeButton(m.screen);
            flow.check("bouton de la garde-robe dans l'inventaire", button != null);
            ScreenDriver.mouse(m, button.getX() + 10, button.getY() + 9);
        });
        flow.capture("inventaire-bouton");
        flow.then(5, m -> {
            AbstractWidget button = ScreenDriver.wardrobeButton(m.screen);
            ScreenDriver.click(m, button.getX() + 10, button.getY() + 9);
        });
        flow.when(10, m -> m.screen instanceof ClothingScreen, m -> flow.check("le bouton ouvre la garde-robe", true));
        flow.textures();
        flow.then(5, m -> ScreenDriver.mouse(m, ScreenDriver.slotX(m, ClothingSlot.NECKLACE.ordinal()),
                ScreenDriver.slotY(m, ClothingSlot.NECKLACE.ordinal())));
        flow.capture("menu-vide-infobulle");
    }

    // ------------------------------------------------------------------------------------------------ habiller

    private void dressing() {
        // Maj + clic : le chapeau va sur la tête.
        flow.then(10, m -> shiftClick(m, find(m, "chapeau/feutre", 0)));
        flow.when(10, m -> worn(m, ClothingSlot.HAT, "chapeau/feutre", 0), m -> flow.check("maj-clic habille", true));
        // Clic : prendre le t-shirt, le poser dans sa case (son contour est vert).
        flow.then(10, m -> clickSlot(m, find(m, "haut/tshirt_fusee", 0)));
        flow.then(5, m -> ScreenDriver.mouse(m, ScreenDriver.slotX(m, ClothingSlot.TOP.ordinal()) + 20,
                ScreenDriver.slotY(m, ClothingSlot.TOP.ordinal()) + 8));
        flow.capture("menu-en-main");
        flow.then(5, m -> clickSlot(m, ClothingSlot.TOP.ordinal()));
        flow.when(10, m -> worn(m, ClothingSlot.TOP, "haut/tshirt_fusee", 0), m -> flow.check("clic habille", true));
        // Changer de coloris : l'autre t-shirt prend la place, l'ancien revient en main puis au sac.
        flow.then(10, m -> clickSlot(m, find(m, "haut/tshirt_fusee", 1)));
        flow.then(10, m -> clickSlot(m, ClothingSlot.TOP.ordinal()));
        flow.then(10, m -> clickSlot(m, ScreenDriver.emptyInventorySlot(m)));
        flow.when(10, m -> worn(m, ClothingSlot.TOP, "haut/tshirt_fusee", 1), m -> {
            flow.check("changement de coloris", true);
            flow.check("l'ancien coloris est revenu au sac", find(m, "haut/tshirt_fusee", 0) > 0);
        });
        for (String piece : List.of("pantalon/jean_patte", "veste/blouson_cuir", "sac/sac_a_dos", "collier/perles",
                "lunettes/vue_rondes", "gants/cuir_classique")) {
            flow.then(6, m -> shiftClick(m, find(m, piece, 0)));
        }
        flow.when(20, m -> ClothingStore.of(m.player.getUUID()).contains(new Worn("gants/cuir_classique", 0)),
                m -> flow.check("la tenue est annoncée", true));
        flow.textures();
        flow.then(10, m -> ScreenDriver.mouse(m, 4, 4));
        flow.capture("menu-habille");

        // Refus : les bottes de cow-boy ne vont pas avec le jean patte d'éph.
        flow.then(10, m -> {
            ClothingStore.clearRefusal();
            shiftClick(m, find(m, "chaussures/cowboy", 0));
        });
        flow.when(10, m -> ClothingStore.lastRefusal() != null, m -> {
            flow.check("refus des bottes avec le jean évasé",
                    "clothing.refusal.conflict".equals(ClothingStore.lastRefusal().key()));
            flow.check("les bottes restent au sac", m.player.getInventory().contains(
                    ClothingItem.of("chaussures/cowboy", 0)));
            ScreenDriver.mouse(m, ScreenDriver.slotX(m, find(m, "chaussures/cowboy", 0)),
                    ScreenDriver.slotY(m, find(m, "chaussures/cowboy", 0)));
        });
        flow.capture("menu-refus");
        // Refus : la salopette prend la place du pantalon.
        flow.then(20, m -> {
            ClothingStore.clearRefusal();
            clickSlot(m, find(m, "gilet/salopette_jean", 0));
        });
        flow.then(10, m -> clickSlot(m, ClothingSlot.VEST.ordinal()));
        flow.when(10, m -> ClothingStore.lastRefusal() != null, m -> {
            flow.check("refus de la salopette sur un pantalon",
                    "clothing.refusal.occupied".equals(ClothingStore.lastRefusal().key()));
            flow.check("la salopette reste en main",
                    ScreenDriver.is(ScreenDriver.container(m).getMenu().getCarried(), "gilet/salopette_jean", 0));
        });
        flow.capture("menu-refus-salopette");
        flow.then(10, m -> clickSlot(m, ScreenDriver.emptyInventorySlot(m)));

        // Retirer, puis les baskets ; glisser sur l'aperçu pour voir le dos.
        flow.then(10, m -> shiftClick(m, ClothingSlot.BAG.ordinal()));
        flow.when(10, m -> !ScreenDriver.container(m).getMenu().slots.get(ClothingSlot.BAG.ordinal()).hasItem(),
                m -> flow.check("maj-clic retire", find(m, "sac/sac_a_dos", 0) > 0));
        flow.then(10, m -> shiftClick(m, find(m, "chaussures/baskets_toile", 0)));
        flow.then(10, m -> shiftClick(m, find(m, "sac/sac_a_dos", 0)));
        flow.textures();
        flow.then(10, m -> {
            float before = ScreenDriver.turn(m);
            ScreenDriver.turnPreview(m, 110);
            flow.check("glisser fait tourner l'aperçu", Math.abs(ScreenDriver.turn(m) - before) > 100);
        });
        flow.capture("menu-de-dos");
        flow.then(10, m -> ScreenDriver.mouse(m, ScreenDriver.slotX(m, ClothingSlot.TOP.ordinal()),
                ScreenDriver.slotY(m, ClothingSlot.TOP.ordinal())));
        flow.capture("menu-infobulle");
    }

    // ------------------------------------------------------------------------------------------------ retour, touche V

    private void returnAndKey() {
        flow.then(10, m -> {
            AbstractContainerScreen<?> screen = ScreenDriver.container(m);
            var back = WardrobeLayout.RETURN_BUTTON;
            ScreenDriver.click(m, screen.getGuiLeft() + back.x() + 8, screen.getGuiTop() + back.y() + 7);
        });
        flow.when(10, m -> m.screen instanceof InventoryScreen, m -> flow.check("retour à l'inventaire", true));
        flow.then(10, m -> m.screen.onClose());
        flow.then(10, m -> ScreenDriver.pressWardrobe());
        flow.when(10, m -> m.screen instanceof ClothingScreen, m -> flow.check("la touche V ouvre", true));
        flow.then(10, m -> m.screen.keyPressed(GLFW.GLFW_KEY_V, GLFW.glfwGetKeyScancode(GLFW.GLFW_KEY_V), 0));
        flow.when(10, m -> m.screen == null, m -> flow.check("la touche V referme", true));
        // Depuis l'inventaire aussi.
        flow.then(10, m -> ScreenDriver.press(m.options.keyInventory));
        // Le clavier de la machine est coupé : l'événement est posté comme le fait le jeu après une touche non prise.
        flow.when(10, m -> m.screen instanceof InventoryScreen, m -> ForgeHooksClient.onScreenKeyPressedPost(m.screen,
                GLFW.GLFW_KEY_V, GLFW.glfwGetKeyScancode(GLFW.GLFW_KEY_V), 0));
        flow.when(10, m -> m.screen instanceof ClothingScreen, m -> flow.check("la touche V marche depuis l'inventaire",
                true));
        flow.then(10, m -> m.player.closeContainer());
    }

    // ------------------------------------------------------------------------------------------------ petite fenêtre

    private void smallWindow() {
        flow.then(10, m -> GLFW.glfwSetWindowSize(m.getWindow().getWindow(), 640, 480));
        flow.then(20, m -> {
            m.options.guiScale().set(0);
            m.resizeDisplay();
        });
        flow.then(10, m -> ScreenDriver.pressWardrobe());
        flow.when(10, m -> m.screen instanceof ClothingScreen, m -> {
            var window = m.getWindow();
            flow.check("interface de 320 x 240", window.getGuiScaledWidth() == 320 && window.getGuiScaledHeight() == 240);
            AbstractContainerScreen<?> screen = ScreenDriver.container(m);
            flow.check("la garde-robe tient entière", screen.getGuiLeft() >= 0 && screen.getGuiTop() >= 0
                    && screen.getGuiLeft() + screen.getXSize() <= 320 && screen.getGuiTop() + screen.getYSize() <= 240);
            ScreenDriver.mouse(m, ScreenDriver.slotX(m, ClothingSlot.SHOES.ordinal()),
                    ScreenDriver.slotY(m, ClothingSlot.SHOES.ordinal()));
        });
        flow.textures();
        flow.capture("petite-fenetre-garde-robe");
        flow.then(10, m -> shiftClick(m, find(m, "chaussures/cowboy", 0)));
        flow.then(5, m -> ScreenDriver.mouse(m, 2, 2));
        flow.capture("petite-fenetre-refus");
        flow.then(10, m -> {
            m.player.closeContainer();
            ScreenDriver.press(m.options.keyInventory);
        });
        flow.when(10, m -> m.screen instanceof InventoryScreen, m -> {
        });
        flow.capture("petite-fenetre-inventaire");
        flow.then(5, m -> {
            m.screen.onClose();
            GLFW.glfwSetWindowSize(m.getWindow().getWindow(), 1280, 720);
        });
        flow.then(20, m -> {
            m.options.guiScale().set(2);
            m.resizeDisplay();
        });
    }

    // ------------------------------------------------------------------------------------------------ créatif

    private void creative() {
        flow.then(10, m -> Scenario.server(m, server -> ScreenDriver.player(server).setGameMode(GameType.CREATIVE)));
        flow.when(20, m -> m.gameMode.hasInfiniteItems(), m -> ScreenDriver.press(m.options.keyInventory));
        flow.when(10, m -> m.screen instanceof CreativeModeInventoryScreen, m -> tab(m,
                BuiltInRegistries.CREATIVE_MODE_TAB.get(CreativeModeTabs.INVENTORY)));
        flow.when(10, m -> ScreenDriver.wardrobeButton(m.screen) != null, m -> {
            AbstractWidget button = ScreenDriver.wardrobeButton(m.screen);
            ScreenDriver.mouse(m, button.getX() + 10, button.getY() + 9);
        });
        flow.capture("creatif-inventaire");
        flow.then(5, m -> {
            AbstractWidget button = ScreenDriver.wardrobeButton(m.screen);
            ScreenDriver.click(m, button.getX() + 10, button.getY() + 9);
        });
        flow.when(10, m -> m.screen instanceof ClothingScreen, m -> flow.check("bouton en créatif", true));
        flow.textures();
        flow.capture("creatif-garde-robe");
        flow.then(5, m -> m.player.closeContainer());
        for (ClothingGroup group : ClothingGroup.values()) {
            flow.then(10, m -> ScreenDriver.press(m.options.keyInventory));
            flow.when(10, m -> m.screen instanceof CreativeModeInventoryScreen, m -> {
                tab(m, ClothingFeature.CREATIVE_TABS.get(group).get());
                ScreenDriver.mouse(m, ScreenDriver.slotX(m, 2), ScreenDriver.slotY(m, 2));
            });
            // La visibilité du bouton est revue au rendu suivant.
            flow.then(5, m -> flow.check("bouton absent de l'onglet " + group.tabName(),
                    ScreenDriver.wardrobeButton(m.screen) == null));
            flow.capture("creatif-" + group.tabName());
            flow.then(5, m -> m.screen.onClose());
        }
        flow.then(10, m -> ScreenDriver.press(m.options.keyInventory));
        flow.when(10, m -> m.screen instanceof CreativeModeInventoryScreen, m -> tab(m,
                BuiltInRegistries.CREATIVE_MODE_TAB.get(CreativeModeTabs.SEARCH)));
        // La recherche porte sur les noms affichés, dans la langue du jeu.
        flow.then(10, m -> bonnet().nameKey().transform(Component::translatable).getString()
                .chars().forEach(c -> m.screen.charTyped((char) c, 0)));
        flow.then(20, m -> {
            var slots = ScreenDriver.container(m).getMenu().slots;
            long found = slots.stream().filter(slot -> ClothingItem.worn(slot.getItem())
                    .filter(worn -> worn.piece().equals(bonnet().id())).isPresent()).count();
            int expected = bonnet().variants().size();
            flow.check("la recherche trouve les coloris du bonnet (" + found + " à l'écran sur " + expected + ")",
                    found >= Math.min(45, expected));
            ScreenDriver.mouse(m, ScreenDriver.slotX(m, 1), ScreenDriver.slotY(m, 1));
        });
        flow.capture("creatif-recherche");
        flow.then(5, m -> m.screen.onClose());
    }

    private static ClothingCatalog.Piece bonnet() {
        return ClothingCatalog.get().pieces().stream().filter(piece -> piece.id().equals("chapeau/bonnet_pompon"))
                .findFirst().orElseThrow();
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

    // ------------------------------------------------------------------------------------------------ objets

    private void items() {
        flow.then(10, m -> {
            Scenario.server(m, server -> ScreenDriver.player(server).setGameMode(GameType.SURVIVAL));
            ScreenDriver.stock(m, STOCK);
            m.player.getInventory().selected = 1;
        });
        flow.then(10, m -> Scenario.server(m, server -> ScreenDriver.player(server)
                .teleportTo(server.overworld(), 0.5, -60, -3, 0, 15)));
        flow.pause(40);
        flow.textures();
        flow.capture("objet-en-main");
        // Au sol, devant le joueur.
        flow.then(5, m -> Scenario.server(m, server -> {
            var level = server.overworld();
            String[] dropped = {"chapeau/feutre#0", "chaussures/cowboy#1", "sac/sac_a_dos#0", "haut/robe_pull#0"};
            for (int i = 0; i < dropped.length; i++) {
                String[] parts = dropped[i].split("#");
                ItemEntity item = new ItemEntity(level, 1.4 - i * 0.6, -59.6, -1.6,
                        ClothingItem.of(parts[0], Integer.parseInt(parts[1])), 0, 0, 0);
                item.setPickUpDelay(32767);
                item.addTag("banc");
                level.addFreshEntity(item);
            }
        }));
        flow.then(5, m -> Scenario.server(m, server -> ScreenDriver.player(server)
                .teleportTo(server.overworld(), 0.5, -60, -3.2, 0, 45)));
        flow.pause(30);
        flow.capture("objet-au-sol");
        flow.then(5, m -> {
            m.player.setXRot(5);
            m.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        });
        flow.pause(20);
        flow.textures();
        flow.capture("objet-troisieme-personne");
        flow.then(5, m -> {
            m.options.setCameraType(CameraType.FIRST_PERSON);
            Scenario.server(m, server -> server.overworld().getAllEntities().forEach(entity -> {
                if (entity.getTags().contains("banc")) {
                    entity.discard();
                }
            }));
        });
        flow.pause(5);
    }
}
