package fr.eriniumgroup.roleplay.character.clothing;

import fr.eriniumgroup.roleplay.character.clothing.data.Wardrobe;
import fr.eriniumgroup.roleplay.character.clothing.item.ClothingItem;
import fr.eriniumgroup.roleplay.character.clothing.logic.WearRules;
import fr.eriniumgroup.roleplay.core.Reference;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Optional;

/** Donner, habiller, déshabiller : les gestes du serveur sur les vêtements d'un joueur. */
public final class Clothes {

    private Clothes() {
    }

    /**
     * Met la pile dans l'inventaire, ou au sol pour ce joueur seul s'il est plein. Ni {@code Inventory.add} seul (en
     * créatif il détruit ce qui ne rentre pas) ni {@code drop} (annulé pour un joueur retenu, l'objet serait détruit).
     */
    public static void give(ServerPlayer player, ItemStack stack) {
        if (stack.isEmpty() || player.getInventory().getFreeSlot() >= 0 && player.getInventory().add(stack)) {
            return;
        }
        ItemEntity entity = new ItemEntity(player.level(), player.getX(), player.getY(), player.getZ(), stack);
        entity.setTarget(player.getUUID());
        entity.setNoPickUpDelay();
        player.level().addFreshEntity(entity);
    }

    /**
     * Habille d'une liste {@code emplacement/piece#coloris}. Une pièce qui ne peut pas être portée (emplacement pris,
     * conflit) va dans l'inventaire ; une entrée inconnue est signalée au journal.
     */
    public static void dress(ServerPlayer player, @Nullable String sex, List<String> entries) {
        Wardrobe wardrobe = Wardrobe.of(player);
        if (wardrobe.blocked()) {
            return;
        }
        for (String entry : entries) {
            int mark = entry.lastIndexOf('#');
            String id = mark < 0 ? entry : entry.substring(0, mark);
            Optional<ClothingCatalog.Piece> piece = ClothingCatalog.get().piece(id);
            if (piece.isEmpty()) {
                Reference.LOGGER.warn("Tenue de départ : vêtement inconnu « {} »", entry);
                continue;
            }
            int variant = 0;
            if (mark >= 0) {
                try {
                    variant = piece.get().clampVariant(Integer.parseInt(entry.substring(mark + 1)));
                } catch (NumberFormatException e) {
                    Reference.LOGGER.warn("Tenue de départ : coloris illisible « {} »", entry);
                }
            }
            ItemStack stack = ClothingItem.of(id, variant);
            ClothingSlot slot = piece.get().slot();
            if (wardrobe.get(slot).isEmpty()
                    && WearRules.canWear(wardrobe.worn(), piece.get(), slot, sex).isEmpty()) {
                wardrobe.set(slot, stack);
            } else {
                give(player, stack);
            }
        }
    }

    /** Rend à l'inventaire les pièces portées qui ne sont pas pour ce sexe (apparence retouchée par le staff). */
    public static void undressUnfit(ServerPlayer player, String sex) {
        Wardrobe wardrobe = Wardrobe.of(player);
        wardrobe.worn().forEach((slot, piece) -> {
            if (!piece.sexes().contains(sex)) {
                ItemStack stack = wardrobe.get(slot);
                wardrobe.set(slot, ItemStack.EMPTY);
                give(player, stack);
            }
        });
    }
}
