package fr.eriniumgroup.roleplay.dev;

import fr.eriniumgroup.roleplay.character.clothing.ClothingSlot;
import fr.eriniumgroup.roleplay.character.clothing.Worn;
import fr.eriniumgroup.roleplay.character.clothing.client.ClothingScreen;
import fr.eriniumgroup.roleplay.character.clothing.client.WardrobeKeys;
import fr.eriniumgroup.roleplay.character.clothing.data.Wardrobe;
import fr.eriniumgroup.roleplay.character.clothing.item.ClothingItem;
import fr.eriniumgroup.roleplay.character.clothing.menu.WardrobeLayout;
import java.lang.reflect.Field;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Développement seulement. Les gestes d'un joueur dans les écrans, pour les bancs et le film : la souris de la machine
 * est coupée, on déplace donc celle du jeu et on appelle les mêmes méthodes qu'elle. Coordonnées d'interface.
 */
final class ScreenDriver {

    private ScreenDriver() {
    }

    // ------------------------------------------------------------------------------------------------ souris

    static void mouse(Minecraft m, double x, double y) {
        try {
            Field fx = MouseHandler.class.getDeclaredField("xpos");
            Field fy = MouseHandler.class.getDeclaredField("ypos");
            fx.setAccessible(true);
            fy.setAccessible(true);
            var window = m.getWindow();
            fx.setDouble(m.mouseHandler, x * window.getScreenWidth() / window.getGuiScaledWidth());
            fy.setDouble(m.mouseHandler, y * window.getScreenHeight() / window.getGuiScaledHeight());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    static double mouseX(Minecraft m) {
        return m.mouseHandler.xpos() * m.getWindow().getGuiScaledWidth() / m.getWindow().getScreenWidth();
    }

    static double mouseY(Minecraft m) {
        return m.mouseHandler.ypos() * m.getWindow().getGuiScaledHeight() / m.getWindow().getScreenHeight();
    }

    static void click(Minecraft m, double x, double y) {
        mouse(m, x, y);
        Screen screen = m.screen;
        screen.mouseClicked(x, y, 0);
        screen.mouseReleased(x, y, 0);
    }

    // ------------------------------------------------------------------------------------------------ cases

    static AbstractContainerScreen<?> container(Minecraft m) {
        if (m.screen instanceof AbstractContainerScreen<?> screen) {
            return screen;
        }
        throw new IllegalStateException("aucun menu ouvert : " + m.screen);
    }

    static double slotX(Minecraft m, int index) {
        AbstractContainerScreen<?> screen = container(m);
        return screen.getGuiLeft() + screen.getMenu().slots.get(index).x + 8;
    }

    static double slotY(Minecraft m, int index) {
        AbstractContainerScreen<?> screen = container(m);
        return screen.getGuiTop() + screen.getMenu().slots.get(index).y + 8;
    }

    static void clickSlot(Minecraft m, int index) {
        click(m, slotX(m, index), slotY(m, index));
    }

    /** Maj + clic : ce que l'écran envoie (la touche Maj de la machine ne se simule pas). */
    static void shiftClick(Minecraft m, int index) {
        mouse(m, slotX(m, index), slotY(m, index));
        m.gameMode.handleInventoryMouseClick(container(m).getMenu().containerId, index, 0, ClickType.QUICK_MOVE,
                m.player);
    }

    /** La case de l'inventaire du joueur (après la garde-robe) qui porte ce vêtement. */
    static int find(Minecraft m, String piece, int variant) {
        var slots = container(m).getMenu().slots;
        for (int i = ClothingSlot.values().length; i < slots.size(); i++) {
            Slot slot = slots.get(i);
            if (is(slot.getItem(), piece, variant)) {
                return i;
            }
        }
        throw new IllegalStateException("absent de l'inventaire : " + piece + " #" + variant);
    }

    static int emptyInventorySlot(Minecraft m) {
        var slots = container(m).getMenu().slots;
        for (int i = ClothingSlot.values().length; i < slots.size(); i++) {
            if (!slots.get(i).hasItem()) {
                return i;
            }
        }
        throw new IllegalStateException("inventaire plein");
    }

    static boolean is(ItemStack stack, String piece, int variant) {
        return ClothingItem.worn(stack).filter(new Worn(piece, variant)::equals).isPresent();
    }

    /** Vrai si la garde-robe ouverte montre cette pièce à cet emplacement. */
    static boolean worn(Minecraft m, ClothingSlot slot, String piece, int variant) {
        return is(container(m).getMenu().slots.get(slot.ordinal()).getItem(), piece, variant);
    }

    // ------------------------------------------------------------------------------------------------ aperçu, touches

    static double previewX(Minecraft m) {
        return container(m).getGuiLeft() + WardrobeLayout.PREVIEW.x() + WardrobeLayout.PREVIEW.width() / 2.0;
    }

    static double previewY(Minecraft m) {
        return container(m).getGuiTop() + WardrobeLayout.PREVIEW.y() + WardrobeLayout.PREVIEW.height() / 2.0;
    }

    /** Fait tourner l'aperçu comme en le faisant glisser de {@code dx} pixels. */
    static void turnPreview(Minecraft m, double dx) {
        double x = previewX(m), y = previewY(m);
        mouse(m, x, y);
        m.screen.mouseClicked(x, y, 0);
        m.screen.mouseDragged(x + dx, y, 0, dx, 0);
        m.screen.mouseReleased(x + dx, y, 0);
        mouse(m, x + dx, y);
    }

    static float turn(Minecraft m) {
        return ((ClothingScreen) m.screen).turn();
    }

    static void press(KeyMapping key) {
        KeyMapping.click(key.getKey());
    }

    static void pressWardrobe() {
        press(WardrobeKeys.OPEN);
    }

    /** Le bouton de la garde-robe posé sur l'inventaire, {@code null} s'il n'y en a pas de visible. */
    static AbstractWidget wardrobeButton(Screen screen) {
        for (GuiEventListener child : screen.children()) {
            if (child instanceof AbstractWidget widget && widget.visible
                    && widget.getClass().getName().endsWith("WardrobeKeys$InventoryButton")) {
                return widget;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------------------------------------ serveur

    static ServerPlayer player(net.minecraft.server.MinecraftServer server) {
        return server.getPlayerList().getPlayers().get(0);
    }

    /** Vide l'inventaire et la garde-robe du joueur puis y range ces vêtements, dans l'ordre, à partir de la barre. */
    static void stock(Minecraft m, java.util.List<String> entries) {
        Scenario.server(m, server -> {
            ServerPlayer player = player(server);
            Wardrobe wardrobe = Wardrobe.of(player);
            for (ClothingSlot slot : ClothingSlot.values()) {
                wardrobe.set(slot, ItemStack.EMPTY);
            }
            player.getInventory().clearContent();
            for (int i = 0; i < entries.size(); i++) {
                String[] parts = entries.get(i).split("#");
                player.getInventory().setItem(i, ClothingItem.of(parts[0], Integer.parseInt(parts[1])));
            }
            player.inventoryMenu.broadcastChanges();
        });
    }
}
