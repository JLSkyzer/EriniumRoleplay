package fr.eriniumgroup.roleplay.character.clothing.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import fr.eriniumgroup.roleplay.character.appearance.Appearance;
import fr.eriniumgroup.roleplay.character.client.AppearanceStore;
import fr.eriniumgroup.roleplay.character.client.PortraitPlayer;
import fr.eriniumgroup.roleplay.character.clothing.ClothingCatalog.Piece;
import fr.eriniumgroup.roleplay.character.clothing.ClothingSlot;
import fr.eriniumgroup.roleplay.character.clothing.Worn;
import fr.eriniumgroup.roleplay.character.clothing.item.ClothingItem;
import fr.eriniumgroup.roleplay.character.clothing.logic.WearRules;
import fr.eriniumgroup.roleplay.character.clothing.menu.ClothingMenu;
import fr.eriniumgroup.roleplay.character.clothing.menu.WardrobeLayout;
import fr.eriniumgroup.roleplay.core.Reference;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Quaternionf;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * La garde-robe : les vêtements à gauche du personnage et les accessoires à droite, de la tête aux pieds, l'inventaire
 * dessous. Le personnage se tourne en le faisant glisser. La pose est jugée par le serveur ; les refus s'affichent au
 * pied du personnage, et la case d'une pièce prise en main ou survolée se colore (vert : elle s'y porte).
 */
public class ClothingScreen extends AbstractContainerScreen<ClothingMenu> {

    /** Durée d'affichage d'un refus, en millisecondes. */
    private static final long REFUSAL_MILLIS = 4000;
    private static final float FRONT = 20;

    private static final int OUTLINE = 0xFF000000;
    private static final int PANEL = 0xFFC6C6C6;
    private static final int LIGHT = 0xFFFFFFFF;
    private static final int SHADE = 0xFF555555;
    private static final int SLOT = 0xFF8B8B8B;
    private static final int SLOT_SHADE = 0xFF373737;
    private static final int FITS = 0xFF4CDB4C;
    private static final int REFUSED = 0xFFE24B4B;
    private static final int TEXT = 0xFF404040;
    private static final int HINT = 0xFF727272;

    @Nullable
    private PortraitPlayer portrait;
    private float turn = FRONT;
    private boolean turning;
    private boolean opened;

    public ClothingScreen(ClothingMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = WardrobeLayout.WIDTH;
        imageHeight = WardrobeLayout.HEIGHT;
        titleLabelX = 8;
        titleLabelY = 6;
    }

    @Override
    protected void init() {
        super.init();
        if (!opened) {
            // Un refus d'une ouverture précédente n'a rien à faire ici ; un redimensionnement garde le refus en cours.
            opened = true;
            ClothingStore.clearRefusal();
        }
        WardrobeLayout.Box back = WardrobeLayout.RETURN_BUTTON;
        IconButton button = new IconButton(leftPos + back.x(), topPos + back.y(), back.width(), back.height(),
                new ItemStack(Items.CHEST), Component.translatable("clothing.screen.back"),
                pressed -> WardrobeKeys.backToInventory());
        addRenderableWidget(button);
    }

    /** L'angle du personnage de l'aperçu, en degrés (0 : de face). */
    public float turn() {
        return turn;
    }

    // ------------------------------------------------------------------------------------------------ dessin

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
        renderRefusal(graphics);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, TEXT, false);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.drawManaged(() -> {
            panel(graphics, leftPos, topPos, imageWidth, imageHeight);
            for (Slot slot : menu.slots) {
                slotFrame(graphics, leftPos + slot.x, topPos + slot.y);
            }
            studio(graphics);
        });
        silhouettes(graphics);
        highlight(graphics);
        preview(graphics);
        if (!turning && WardrobeLayout.PREVIEW.contains(mouseX, mouseY, leftPos, topPos)) {
            turnHint(graphics);
        }
    }

    /** Dans la barre du titre, avant le bouton de retour : sur l'aperçu, il recouvrirait les chapeaux. */
    private void turnHint(GuiGraphics graphics) {
        Component hint = Component.translatable("clothing.screen.turn_hint");
        int x = WardrobeLayout.RETURN_BUTTON.x() - 5 - font.width(hint);
        if (x >= titleLabelX + font.width(title) + 6) {
            graphics.drawString(font, hint, leftPos + x, topPos + titleLabelY, HINT, false);
        }
    }

    /** Le panneau des menus du jeu : contour noir arrondi, lumière en haut à gauche, ombre en bas à droite. */
    private static void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x + 2, y, x + w - 2, y + 1, OUTLINE);
        g.fill(x + 2, y + h - 1, x + w - 2, y + h, OUTLINE);
        g.fill(x, y + 2, x + 1, y + h - 2, OUTLINE);
        g.fill(x + w - 1, y + 2, x + w, y + h - 2, OUTLINE);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, PANEL);
        g.fill(x + 1, y + 1, x + 2, y + 2, OUTLINE);
        g.fill(x + w - 2, y + 1, x + w - 1, y + 2, OUTLINE);
        g.fill(x + 1, y + h - 2, x + 2, y + h - 1, OUTLINE);
        g.fill(x + w - 2, y + h - 2, x + w - 1, y + h - 1, OUTLINE);
        g.fill(x + 2, y + 1, x + w - 3, y + 3, LIGHT);
        g.fill(x + 1, y + 2, x + 3, y + h - 3, LIGHT);
        g.fill(x + 3, y + h - 3, x + w - 2, y + h - 1, SHADE);
        g.fill(x + w - 3, y + 3, x + w - 1, y + h - 2, SHADE);
    }

    /** Une case enfoncée autour d'un objet placé en ({@code x}, {@code y}). */
    private static void slotFrame(GuiGraphics g, int x, int y) {
        g.fill(x - 1, y - 1, x + 17, y + 17, SLOT);
        g.fill(x - 1, y - 1, x + 16, y, SLOT_SHADE);
        g.fill(x - 1, y - 1, x, y + 16, SLOT_SHADE);
        g.fill(x, y + 16, x + 17, y + 17, LIGHT);
        g.fill(x + 16, y, x + 17, y + 17, LIGHT);
    }

    /** Le fond de l'aperçu : le même ciel de fin de journée que la création du personnage. */
    private void studio(GuiGraphics g) {
        WardrobeLayout.Box box = WardrobeLayout.PREVIEW;
        int left = leftPos + box.x(), top = topPos + box.y();
        int right = left + box.width(), bottom = top + box.height();
        g.fill(left, top, right, bottom, SLOT_SHADE);
        g.fill(left + 1, top + 1, right, bottom, LIGHT);
        int floor = topPos + WardrobeLayout.previewFeet() - 10;
        g.fillGradient(left + 1, top + 1, right - 1, floor, 0xFF22303E, 0xFF51697A);
        g.fillGradient(left + 1, floor, right - 1, bottom - 1, 0xFF2E2A2A, 0xFF17171A);
    }

    private void silhouettes(GuiGraphics graphics) {
        RenderSystem.enableBlend();
        for (Slot slot : menu.slots) {
            if (slot instanceof ClothingMenu.WardrobeSlot wardrobe && !slot.hasItem()) {
                graphics.blit(Reference.id(wardrobe.clothingSlot().emptyIconPath()), leftPos + slot.x, topPos + slot.y,
                        16, 16, 0, 0, 64, 64, 64, 64);
            }
        }
        RenderSystem.disableBlend();
    }

    /** La case qu'occuperait la pièce en main, sinon la pièce survolée dans l'inventaire : verte, ou rouge. */
    private void highlight(GuiGraphics graphics) {
        ItemStack stack = menu.getCarried();
        if (stack.isEmpty() && hoveredSlot != null && !(hoveredSlot instanceof ClothingMenu.WardrobeSlot)) {
            stack = hoveredSlot.getItem();
        }
        Optional<Piece> piece = ClothingItem.piece(stack);
        if (piece.isEmpty()) {
            return;
        }
        ClothingSlot into = piece.get().slot();
        WardrobeLayout.Cell cell = WardrobeLayout.slot(into);
        int color = menu.refusal(stack, into).isEmpty() ? FITS : REFUSED;
        graphics.renderOutline(leftPos + cell.x() - 1, topPos + cell.y() - 1, 18, 18, color);
    }

    // ------------------------------------------------------------------------------------------------ aperçu

    /** Ce que montrent les cases, sans attendre l'annonce du serveur. */
    private List<Worn> outfit() {
        List<Worn> outfit = new ArrayList<>();
        for (int i = 0; i < ClothingMenu.WARDROBE; i++) {
            ClothingItem.worn(menu.slots.get(i).getItem()).ifPresent(outfit::add);
        }
        return outfit;
    }

    private void preview(GuiGraphics graphics) {
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null) {
            return;
        }
        Appearance appearance = AppearanceStore.of(player.getUUID());
        LivingEntity shown = player;
        if (appearance != null) {
            if (portrait == null || portrait.level() != minecraft.level) {
                portrait = new PortraitPlayer(minecraft.level, appearance);
            }
            portrait.appearance(appearance);
            portrait.outfit(outfit());
            // Rien tant que la peau n'est pas composée : sinon le personnage par défaut apparaît un instant.
            if (portrait.dressed().skin() == null) {
                return;
            }
            shown = portrait;
        }
        draw(graphics, shown);
    }

    private void draw(GuiGraphics graphics, LivingEntity entity) {
        WardrobeLayout.Box box = WardrobeLayout.PREVIEW;
        float yBodyRot = entity.yBodyRot, yBodyRotO = entity.yBodyRotO, yRot = entity.getYRot();
        float xRot = entity.getXRot(), xRotO = entity.xRotO;
        float yHeadRot = entity.yHeadRot, yHeadRotO = entity.yHeadRotO;
        float facing = 180 + turn;
        entity.yBodyRot = entity.yBodyRotO = facing;
        entity.setYRot(facing);
        entity.yHeadRot = entity.yHeadRotO = facing;
        entity.setXRot(0);
        entity.xRotO = 0;
        int scale = WardrobeLayout.previewScale();
        graphics.enableScissor(leftPos + box.x() + 1, topPos + box.y() + 1, leftPos + box.x() + box.width() - 1,
                topPos + box.y() + box.height() - 1);
        graphics.pose().pushPose();
        // Assez en avant pour que le fond ne coupe pas l'arrière du personnage.
        graphics.pose().translate(0, 0, scale);
        InventoryScreen.renderEntityInInventory(graphics, leftPos + box.x() + box.width() / 2,
                topPos + WardrobeLayout.previewFeet(), scale, new Quaternionf().rotationZ((float) Math.PI), null,
                entity);
        graphics.pose().popPose();
        graphics.disableScissor();
        entity.yBodyRot = yBodyRot;
        entity.yBodyRotO = yBodyRotO;
        entity.setYRot(yRot);
        entity.setXRot(xRot);
        entity.xRotO = xRotO;
        entity.yHeadRot = yHeadRot;
        entity.yHeadRotO = yHeadRotO;
    }

    // ------------------------------------------------------------------------------------------------ messages

    /** Le refus du serveur, au pied du personnage. */
    private void renderRefusal(GuiGraphics graphics) {
        ClothingStore.Refusal refusal = ClothingStore.lastRefusal();
        if (refusal == null || System.currentTimeMillis() - refusal.at() > REFUSAL_MILLIS) {
            return;
        }
        WardrobeLayout.Box box = WardrobeLayout.PREVIEW;
        Component message = refusal.argumentKey().isEmpty() ? Component.translatable(refusal.key())
                : Component.translatable(refusal.key(), Component.translatable(refusal.argumentKey()));
        List<FormattedCharSequence> lines = font.split(message, box.width() - 12);
        int height = lines.size() * 10 + 6;
        int left = leftPos + box.x() + 2, right = leftPos + box.x() + box.width() - 2;
        int bottom = topPos + box.y() + box.height() - 2, top = bottom - height;
        graphics.pose().pushPose();
        // Devant le personnage et les objets, sous les infobulles.
        graphics.pose().translate(0, 0, 300);
        graphics.fill(left, top, right, bottom, 0xF0300C0C);
        graphics.renderOutline(left, top, right - left, height, REFUSED);
        int y = top + 4;
        for (FormattedCharSequence line : lines) {
            graphics.drawString(font, line, (left + right - font.width(line)) / 2, y, 0xFFFFC9C9, false);
            y += 10;
        }
        graphics.pose().popPose();
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        if (hoveredSlot instanceof ClothingMenu.WardrobeSlot slot && menu.getCarried().isEmpty()) {
            if (!slot.hasItem()) {
                graphics.renderTooltip(font, Component.translatable(slot.clothingSlot().nameKey()), mouseX, mouseY);
                return;
            }
            ItemStack stack = slot.getItem();
            List<Component> lines = new ArrayList<>(getTooltipFromContainerItem(stack));
            if (hidden(slot.clothingSlot())) {
                lines.add(Component.translatable("clothing.screen.hidden").withStyle(ChatFormatting.YELLOW));
            }
            lines.add(Component.translatable("clothing.screen.take_off").withStyle(ChatFormatting.DARK_GRAY));
            graphics.renderTooltip(font, lines, stack.getTooltipImage(), stack, mouseX, mouseY);
            return;
        }
        super.renderTooltip(graphics, mouseX, mouseY);
    }

    /** Portée mais non dessinée (un haut sous une veste fermée, par exemple). */
    private boolean hidden(ClothingSlot slot) {
        java.util.Map<ClothingSlot, Piece> worn = new java.util.EnumMap<>(ClothingSlot.class);
        for (ClothingSlot each : ClothingSlot.values()) {
            ClothingItem.piece(menu.slots.get(each.ordinal()).getItem()).ifPresent(piece -> worn.put(each, piece));
        }
        return WearRules.hidden(worn).contains(slot);
    }

    // ------------------------------------------------------------------------------------------------ souris, clavier

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && menu.getCarried().isEmpty()
                && WardrobeLayout.PREVIEW.contains(mouseX, mouseY, leftPos, topPos)) {
            turning = true;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (turning) {
            turn = (turn + (float) dragX * 1.5f) % 360;
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (turning) {
            turning = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // La touche qui ouvre la garde-robe la referme aussi.
        if (WardrobeKeys.OPEN.isActiveAndMatches(InputConstants.getKey(keyCode, scanCode))) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
