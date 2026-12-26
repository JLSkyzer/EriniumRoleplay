package fr.eriniumgroup.roleplay.character.clothing.client;

import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

/** Fait dessiner l'objet vêtement par {@link ClothingItemRenderer}. */
public final class ClothingItemExtensions implements IClientItemExtensions {

    public static final ClothingItemExtensions INSTANCE = new ClothingItemExtensions();

    private ClothingItemExtensions() {
    }

    @Override
    public BlockEntityWithoutLevelRenderer getCustomRenderer() {
        return ClothingItemRenderer.get();
    }
}
