package fr.eriniumgroup.roleplay.character.clothing.item;

import fr.eriniumgroup.roleplay.character.clothing.ClothingCatalog;
import fr.eriniumgroup.roleplay.character.clothing.ClothingCatalog.Piece;
import fr.eriniumgroup.roleplay.character.clothing.ClothingFeature;
import fr.eriniumgroup.roleplay.character.clothing.Worn;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Optional;

/**
 * Un vêtement : {@code erinium_roleplay:clothing}, NBT {@code piece} (identifiant du catalogue) et {@code variant}
 * (indice du coloris).
 */
public class ClothingItem extends Item {

    public static final String PIECE = "piece";
    public static final String VARIANT = "variant";

    public ClothingItem(Properties properties) {
        super(properties);
    }

    public static ItemStack of(String piece, int variant) {
        ItemStack stack = new ItemStack(ClothingFeature.CLOTHING.get());
        CompoundTag tag = stack.getOrCreateTag();
        tag.putString(PIECE, piece);
        tag.putInt(VARIANT, variant);
        return stack;
    }

    /** La pièce et le coloris écrits sur la pile, qu'ils soient ou non au catalogue. */
    public static Optional<Worn> worn(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (!(stack.getItem() instanceof ClothingItem) || tag == null || !tag.contains(PIECE, Tag.TAG_STRING)) {
            return Optional.empty();
        }
        String piece = tag.getString(PIECE);
        return piece.length() > Worn.MAX_ID ? Optional.empty() : Optional.of(new Worn(piece, tag.getInt(VARIANT)));
    }

    /** La pièce du catalogue que porte la pile ; vide pour autre chose qu'un vêtement connu. */
    public static Optional<Piece> piece(ItemStack stack) {
        return worn(stack).flatMap(worn -> ClothingCatalog.get().piece(worn.piece()));
    }

    @Override
    public Component getName(ItemStack stack) {
        return piece(stack).<Component>map(piece -> Component.translatable(piece.nameKey()))
                .orElseGet(() -> super.getName(stack));
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        piece(stack).ifPresent(piece -> {
            tooltip.add(Component.translatable(piece.slot().nameKey()).withStyle(ChatFormatting.GRAY));
            int variant = piece.clampVariant(stack.getOrCreateTag().getInt(VARIANT));
            tooltip.add(Component.translatable(piece.variants().get(variant).key()).withStyle(ChatFormatting.GRAY));
        });
    }
}
