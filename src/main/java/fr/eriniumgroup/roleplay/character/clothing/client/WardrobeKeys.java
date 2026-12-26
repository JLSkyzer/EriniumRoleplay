package fr.eriniumgroup.roleplay.character.clothing.client;

import com.mojang.blaze3d.platform.InputConstants;
import fr.eriniumgroup.roleplay.character.clothing.ClothingFeature;
import fr.eriniumgroup.roleplay.character.clothing.item.ClothingItem;
import fr.eriniumgroup.roleplay.character.clothing.network.ClothingPackets;
import fr.eriniumgroup.roleplay.core.Reference;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.lwjgl.glfw.GLFW;

/**
 * Ouvrir et quitter la garde-robe : la touche V (modifiable), le bouton de l'inventaire en survie et en créatif, et le
 * retour à l'inventaire. L'écran du menu est aussi enregistré ici.
 */
public final class WardrobeKeys {

    public static final KeyMapping OPEN = new KeyMapping("key.erinium_roleplay.wardrobe", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_V, "key.categories.erinium_roleplay");

    private WardrobeKeys() {
    }

    /** Demande au serveur d'ouvrir la garde-robe. Rien tant qu'un objet est tenu au curseur : il serait perdu. */
    public static void open() {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || player.isSpectator()) {
            return;
        }
        if (minecraft.screen instanceof AbstractContainerScreen<?> screen) {
            if (!screen.getMenu().getCarried().isEmpty()) {
                return;
            }
            // Ce qui reste dans la grille de fabrication revient dans le sac avant de changer d'écran.
            if (screen instanceof InventoryScreen && crafting(player.inventoryMenu)) {
                player.closeContainer();
            }
        }
        ClothingPackets.requestOpen();
    }

    /** De la garde-robe à l'inventaire ; en créatif, le jeu ouvre alors celui du créatif. */
    public static void backToInventory() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || !minecraft.player.containerMenu.getCarried().isEmpty()) {
            return;
        }
        minecraft.player.closeContainer();
        minecraft.setScreen(new InventoryScreen(minecraft.player));
    }

    private static boolean crafting(InventoryMenu menu) {
        for (int i = InventoryMenu.CRAFT_SLOT_START; i < InventoryMenu.CRAFT_SLOT_END; i++) {
            if (!menu.getSlot(i).getItem().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** Le bouton posé sur l'inventaire. Il suit le panneau, que le livre de recettes déplace. */
    static final class InventoryButton extends IconButton {

        private final AbstractContainerScreen<?> screen;

        private InventoryButton(AbstractContainerScreen<?> screen) {
            super(0, 0, 20, 18, icon(), Component.translatable("clothing.button.open", OPEN.getTranslatedKeyMessage()),
                    pressed -> WardrobeKeys.open());
            this.screen = screen;
            follow();
        }

        private static ItemStack icon() {
            return ClothingItem.of("haut/tshirt_raglan", 0);
        }

        /** En survie : à côté du livre de recettes. En créatif : sur l'onglet de l'inventaire seulement. */
        void follow() {
            if (screen instanceof CreativeModeInventoryScreen creative) {
                visible = creative.isInventoryOpen();
                setPosition(screen.getGuiLeft() + 144, screen.getGuiTop() + 20);
            } else {
                setPosition(screen.getGuiLeft() + 128, screen.getGuiTop() + 61);
            }
        }
    }

    private static boolean inventory(Screen screen) {
        return screen instanceof InventoryScreen
                || screen instanceof CreativeModeInventoryScreen creative && creative.isInventoryOpen();
    }

    @Mod.EventBusSubscriber(modid = Reference.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Registration {

        @SubscribeEvent
        public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
            event.register(OPEN);
        }

        @SubscribeEvent
        public static void onClientSetup(FMLClientSetupEvent event) {
            event.enqueueWork(() -> MenuScreens.register(ClothingFeature.MENU.get(), ClothingScreen::new));
        }
    }

    @Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Dist.CLIENT)
    public static final class Input {

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            while (event.phase == TickEvent.Phase.END && OPEN.consumeClick()) {
                if (Minecraft.getInstance().screen == null) {
                    open();
                }
            }
        }

        /** La touche marche aussi depuis l'inventaire (hors des champs de recherche, qui la gardent). */
        @SubscribeEvent
        public static void onKey(ScreenEvent.KeyPressed.Post event) {
            if (inventory(event.getScreen())
                    && OPEN.isActiveAndMatches(InputConstants.getKey(event.getKeyCode(), event.getScanCode()))) {
                open();
                event.setCanceled(true);
            }
        }

        @SubscribeEvent
        public static void onScreenInit(ScreenEvent.Init.Post event) {
            if (event.getScreen() instanceof InventoryScreen
                    || event.getScreen() instanceof CreativeModeInventoryScreen) {
                event.addListener(new InventoryButton((AbstractContainerScreen<?>) event.getScreen()));
            }
        }

        @SubscribeEvent
        public static void onScreenRender(ScreenEvent.Render.Pre event) {
            for (GuiEventListener child : event.getScreen().children()) {
                if (child instanceof InventoryButton button) {
                    button.follow();
                }
            }
        }
    }
}
