package fr.eriniumgroup.roleplay.character.clothing.data;

import fr.eriniumgroup.roleplay.character.clothing.ClothingCatalog;
import fr.eriniumgroup.roleplay.character.clothing.ClothingSlot;
import fr.eriniumgroup.roleplay.character.clothing.Worn;
import fr.eriniumgroup.roleplay.character.clothing.item.ClothingItem;
import fr.eriniumgroup.roleplay.core.Reference;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.items.ItemStackHandler;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Les vingt-deux vêtements portés par un joueur, à part de son inventaire et de son armure. Capacité attachée au joueur,
 * sauvegardée dans ses playerdata et recopiée à la mort. La case {@code n} est l'emplacement de rang d'ordre {@code n}
 * de {@link ClothingSlot}.
 */
public final class Wardrobe extends ItemStackHandler {

    public static final int VERSION = 1;
    public static final Capability<Wardrobe> CAPABILITY = CapabilityManager.get(new CapabilityToken<>() {
    });

    /** Des données d'une version plus récente ou abîmées : réécrites telles quelles, rien n'y est changé. */
    @Nullable
    private CompoundTag foreign;

    public Wardrobe() {
        super(ClothingSlot.values().length);
    }

    public static Wardrobe of(Player player) {
        return player.getCapability(CAPABILITY)
                .orElseThrow(() -> new IllegalStateException("joueur sans garde-robe"));
    }

    public boolean blocked() {
        return foreign != null;
    }

    public ItemStack get(ClothingSlot slot) {
        return getStackInSlot(slot.ordinal());
    }

    public void set(ClothingSlot slot, ItemStack stack) {
        setStackInSlot(slot.ordinal(), stack);
    }

    /** Les pièces du catalogue portées, par emplacement ; une pièce inconnue ne compte pas. */
    public Map<ClothingSlot, ClothingCatalog.Piece> worn() {
        Map<ClothingSlot, ClothingCatalog.Piece> worn = new EnumMap<>(ClothingSlot.class);
        for (ClothingSlot slot : ClothingSlot.values()) {
            ClothingItem.piece(get(slot)).ifPresent(piece -> worn.put(slot, piece));
        }
        return worn;
    }

    /** Ce que les autres doivent voir : la pièce et le coloris de chaque emplacement occupé. */
    public List<Worn> outfit() {
        List<Worn> outfit = new ArrayList<>();
        for (ClothingSlot slot : ClothingSlot.values()) {
            ClothingItem.worn(get(slot)).ifPresent(outfit::add);
        }
        return outfit;
    }

    /** La tenue lue dans une garde-robe écrite par {@link #serializeNBT()}, sans recréer d'objets. */
    public static List<Worn> outfitOf(CompoundTag written) {
        List<Worn> outfit = new ArrayList<>();
        if (written.getInt("version") != VERSION) {
            return outfit;
        }
        for (Tag element : written.getList("items", Tag.TAG_COMPOUND)) {
            CompoundTag tag = ((CompoundTag) element).getCompound("tag");
            String piece = tag.getString(ClothingItem.PIECE);
            if (!piece.isEmpty() && piece.length() <= Worn.MAX_ID) {
                outfit.add(new Worn(piece, tag.getInt(ClothingItem.VARIANT)));
            }
        }
        return outfit;
    }

    @Override
    public int getSlotLimit(int slot) {
        return 1;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return foreign == null && ClothingItem.piece(stack)
                .map(piece -> piece.slot().ordinal() == slot)
                .orElse(false);
    }

    /** Rangés par identifiant d'emplacement et non par indice : l'ordre des cases peut changer sans rien mélanger. */
    @Override
    public CompoundTag serializeNBT() {
        if (foreign != null) {
            return foreign.copy();
        }
        ListTag items = new ListTag();
        for (ClothingSlot slot : ClothingSlot.values()) {
            ItemStack stack = get(slot);
            if (!stack.isEmpty()) {
                CompoundTag entry = stack.save(new CompoundTag());
                entry.putString("slot", slot.id());
                items.add(entry);
            }
        }
        CompoundTag tag = new CompoundTag();
        tag.putInt("version", VERSION);
        tag.put("items", items);
        return tag;
    }

    /** Une garde-robe vide ou absente s'écrit {@code {}} : elle vide les cases. */
    @Override
    public void deserializeNBT(CompoundTag written) {
        foreign = null;
        for (int slot = 0; slot < getSlots(); slot++) {
            stacks.set(slot, ItemStack.EMPTY);
        }
        if (written.isEmpty()) {
            return;
        }
        if (written.getInt("version") != VERSION) {
            keep(written);
            return;
        }
        for (Tag element : written.getList("items", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) element;
            ClothingSlot slot = ClothingSlot.byId(entry.getString("slot"));
            ItemStack stack = ItemStack.of(entry);
            if (slot == null || stack.isEmpty() || !get(slot).isEmpty()) {
                keep(written);
                return;
            }
            stacks.set(slot.ordinal(), stack);
        }
    }

    private void keep(CompoundTag written) {
        Reference.LOGGER.error("Garde-robe illisible (version plus récente du mod ?) : elle n'est pas modifiée.");
        for (int slot = 0; slot < getSlots(); slot++) {
            stacks.set(slot, ItemStack.EMPTY);
        }
        foreign = written.copy();
    }

    /** Une case d'une garde-robe illisible ne reçoit rien : ce qu'on y poserait serait perdu. */
    @Override
    public void setStackInSlot(int slot, ItemStack stack) {
        if (foreign == null) {
            super.setStackInSlot(slot, stack);
        }
    }
}
