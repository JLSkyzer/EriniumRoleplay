package fr.eriniumgroup.roleplay.character.clothing.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Un bouton du jeu qui montre un objet à la place d'un texte ; le texte sert d'infobulle et au narrateur. */
public class IconButton extends Button {

    private final ItemStack icon;

    public IconButton(int x, int y, int width, int height, ItemStack icon, Component label, OnPress onPress) {
        super(x, y, width, height, label, onPress, DEFAULT_NARRATION);
        this.icon = icon;
        setTooltip(Tooltip.create(label));
    }

    /* À la place du texte du bouton : l'objet, réduit pour tenir dans le cadre. */
    @Override
    public void renderString(GuiGraphics graphics, Font font, int color) {
        float scale = Math.min(1, (Math.min(width, height) - 3) / 16f);
        graphics.pose().pushPose();
        graphics.pose().translate(getX() + width / 2f, getY() + height / 2f, 0);
        graphics.pose().scale(scale, scale, 1);
        graphics.renderItem(icon, -8, -8);
        graphics.pose().popPose();
    }
}
