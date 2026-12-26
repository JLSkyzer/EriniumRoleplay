package fr.eriniumgroup.roleplay.character.clothing.menu;

import fr.eriniumgroup.roleplay.character.clothing.ClothingCatalog.Piece;
import fr.eriniumgroup.roleplay.character.clothing.ClothingFeature;
import fr.eriniumgroup.roleplay.character.clothing.ClothingSlot;
import fr.eriniumgroup.roleplay.character.clothing.data.Wardrobe;
import fr.eriniumgroup.roleplay.character.clothing.item.ClothingItem;
import fr.eriniumgroup.roleplay.character.clothing.logic.WearRules;
import fr.eriniumgroup.roleplay.character.clothing.network.ClothingPackets;
import fr.eriniumgroup.roleplay.core.hold.PlayerHold;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.SlotItemHandler;

import javax.annotation.Nullable;
import java.util.Optional;

/**
 * La garde-robe puis l'inventaire. Cases {@code 0} à {@code 21} : les emplacements de {@link ClothingSlot}, dans son
 * ordre ; {@code 22} à {@code 48} : l'inventaire ; {@code 49} à {@code 57} : la barre d'action. Le serveur juge chaque
 * pose par {@link WearRules} ; le client, qui a le même catalogue, prédit la même réponse.
 */
public class ClothingMenu extends AbstractContainerMenu {

    public static final int WARDROBE = ClothingSlot.values().length;
    public static final int INVENTORY_END = WARDROBE + 36;

    /* Disposition provisoire, à la mesure d'un écran de 176 x 222 : deux colonnes de six à gauche, deux de cinq à droite,
       le personnage au milieu. */
    private static final int[] COLUMNS = {8, 26, 134, 152};
    private static final int FIRST_ROW = 18;
    private static final int INVENTORY_TOP = 140;
    private static final int HOTBAR_TOP = 198;

    private final Wardrobe wardrobe;
    @Nullable
    private final String sex;

    /** Côté serveur : sur la vraie garde-robe du joueur. */
    public ClothingMenu(int id, Inventory inventory, Wardrobe wardrobe, @Nullable String sex) {
        super(ClothingFeature.MENU.get(), id);
        this.wardrobe = wardrobe;
        this.sex = sex;
        for (ClothingSlot slot : ClothingSlot.values()) {
            int index = slot.ordinal();
            int column = index < 12 ? index / 6 : 2 + (index - 12) / 5;
            int row = index < 12 ? index % 6 : (index - 12) % 5;
            addSlot(new WardrobeSlot(slot, COLUMNS[column], FIRST_ROW + row * 18));
        }
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, 9 + row * 9 + column, 8 + column * 18, INVENTORY_TOP + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, 8 + column * 18, HOTBAR_TOP));
        }
    }

    /** Côté client : une copie que les cases remplissent, et le sexe envoyé à l'ouverture. */
    public ClothingMenu(int id, Inventory inventory, FriendlyByteBuf data) {
        this(id, inventory, new Wardrobe(), readSex(data));
    }

    @Nullable
    private static String readSex(FriendlyByteBuf data) {
        String sex = data.readUtf(1);
        return sex.isEmpty() ? null : sex;
    }

    /** Le sexe du personnage, {@code null} sans personnage. */
    @Nullable
    public String sex() {
        return sex;
    }

    /** Pourquoi cette pile ne peut pas aller dans cet emplacement ; vide si elle le peut ou n'est pas un vêtement. */
    public Optional<WearRules.Refusal> refusal(ItemStack stack, ClothingSlot into) {
        Optional<Piece> piece = ClothingItem.piece(stack);
        return piece.flatMap(found -> WearRules.canWear(wardrobe.worn(), found, into, sex));
    }

    /** Une case de la garde-robe : l'écran y dessine la silhouette de son emplacement quand elle est vide. */
    public final class WardrobeSlot extends SlotItemHandler {

        private final ClothingSlot clothingSlot;

        private WardrobeSlot(ClothingSlot slot, int x, int y) {
            super(wardrobe, slot.ordinal(), x, y);
            this.clothingSlot = slot;
        }

        public ClothingSlot clothingSlot() {
            return clothingSlot;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return !wardrobe.blocked() && ClothingItem.piece(stack).isPresent() && refusal(stack, clothingSlot).isEmpty();
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }

        /* La version de Forge vide la case un instant pour répondre : inutile ici, c'est toujours un. */
        @Override
        public int getMaxStackSize(ItemStack stack) {
            return 1;
        }
    }

    @Override
    public void clicked(int slotId, int button, ClickType type, Player player) {
        if (player instanceof ServerPlayer server && slotId >= 0 && slotId < WARDROBE) {
            ItemStack incoming = type == ClickType.PICKUP ? getCarried()
                    : type == ClickType.SWAP && (button >= 0 && button < 9 || button == Inventory.SLOT_OFFHAND)
                    ? player.getInventory().getItem(button) : ItemStack.EMPTY;
            refusal(incoming, ClothingSlot.values()[slotId])
                    .ifPresent(refusal -> ClothingPackets.refuse(server, refusal));
        }
        super.clicked(slotId, button, type, player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack before = stack.copy();
        Optional<Piece> piece = ClothingItem.piece(stack);
        boolean moved;
        if (index < WARDROBE) {
            moved = moveItemStackTo(stack, WARDROBE, INVENTORY_END, true);
        } else if (piece.isPresent()) {
            ClothingSlot into = piece.get().slot();
            if (slots.get(into.ordinal()).hasItem()) {
                if (player instanceof ServerPlayer server) {
                    ClothingPackets.refuse(server, "clothing.refusal.taken", "");
                }
                return ItemStack.EMPTY;
            }
            if (player instanceof ServerPlayer server) {
                refusal(stack, into).ifPresent(refusal -> ClothingPackets.refuse(server, refusal));
            }
            moved = moveItemStackTo(stack, into.ordinal(), into.ordinal() + 1, false);
        } else if (index < WARDROBE + 27) {
            moved = moveItemStackTo(stack, WARDROBE + 27, INVENTORY_END, false);
        } else {
            moved = moveItemStackTo(stack, WARDROBE, WARDROBE + 27, false);
        }
        if (!moved) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return before;
    }

    /** Fermé dès que le joueur est retenu, mort, ou que ce n'est plus sa garde-robe (réapparition). */
    @Override
    public boolean stillValid(Player player) {
        return !(player instanceof ServerPlayer server)
                || !PlayerHold.isHeld(server) && server.isAlive() && Wardrobe.of(server) == wardrobe;
    }
}
