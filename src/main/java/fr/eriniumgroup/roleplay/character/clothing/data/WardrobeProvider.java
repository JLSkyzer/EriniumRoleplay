package fr.eriniumgroup.roleplay.character.clothing.data;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.util.LazyOptional;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/** Attache la garde-robe à un joueur ; Forge l'écrit dans ses playerdata. */
public final class WardrobeProvider implements ICapabilitySerializable<CompoundTag> {

    private final Wardrobe wardrobe = new Wardrobe();
    private LazyOptional<Wardrobe> optional = LazyOptional.of(() -> wardrobe);

    @Nonnull
    @Override
    public <T> LazyOptional<T> getCapability(@Nonnull Capability<T> capability, @Nullable Direction side) {
        if (!optional.isPresent()) {
            // Invalidée puis relue (recopie à la mort) : la même garde-robe.
            optional = LazyOptional.of(() -> wardrobe);
        }
        return Wardrobe.CAPABILITY.orEmpty(capability, optional);
    }

    public void invalidate() {
        optional.invalidate();
    }

    @Override
    public CompoundTag serializeNBT() {
        return wardrobe.serializeNBT();
    }

    @Override
    public void deserializeNBT(CompoundTag tag) {
        wardrobe.deserializeNBT(tag);
    }
}
