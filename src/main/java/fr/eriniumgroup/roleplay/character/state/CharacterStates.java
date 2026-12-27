package fr.eriniumgroup.roleplay.character.state;

import fr.eriniumgroup.roleplay.character.data.CharacterData;
import fr.eriniumgroup.roleplay.character.data.CharacterRecord;
import fr.eriniumgroup.roleplay.character.clothing.Clothes;
import fr.eriniumgroup.roleplay.character.clothing.Worn;
import fr.eriniumgroup.roleplay.character.clothing.data.Wardrobe;
import fr.eriniumgroup.roleplay.core.Reference;
import fr.eriniumgroup.roleplay.core.hold.PlayerHold;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Un inventaire et une position par personnage. Tout est rangé dans les données persistantes du joueur (voir
 * {@link CharacterLedger}) : un seul fichier, écrit d'un coup par le jeu, donc ni duplication ni perte après un arrêt
 * brutal. Appelé sur le fil serveur seulement, pour un joueur vivant.
 */
public final class CharacterStates {

    private CharacterStates() {
    }

    /** Joueur d'avant : ses affaires actuelles vont à ce personnage, sans rien déplacer. */
    public static void adopt(ServerPlayer player, UUID character) {
        ledger(player).adopt(character);
    }

    /**
     * Range l'état du personnage en cours et reprend celui de {@code character} ; neuf s'il n'a jamais été joué. Les
     * retenues sont suspendues le temps du changement : c'est le mod qui déplace le joueur.
     */
    public static CharacterLedger.Outcome switchTo(ServerPlayer player, UUID character) {
        CharacterLedger ledger = ledger(player);
        if (!ledger.readable()) {
            Reference.LOGGER.error("Registre des personnages de {} illisible : son inventaire n'est pas changé.",
                    player.getGameProfile().getName());
            return CharacterLedger.Outcome.BLOCKED;
        }
        CharacterData data = CharacterData.get(player.server);
        if (!data.blocked()) {
            CharacterData.Account account = data.account(player.getUUID());
            if (ledger.adoptOrphan(character, account.characters().stream().map(CharacterRecord::id).toList(),
                    account.wiped())) {
                Reference.LOGGER.warn("{} : le personnage en cours n'existe plus (arrêt brutal ?), ses affaires passent "
                        + "au personnage {}.", player.getGameProfile().getName(), character);
            }
        }
        CharacterLedger.Outcome[] outcome = new CharacterLedger.Outcome[1];
        PlayerHold.suspend(player, () -> {
            CharacterLedger.Switch change = ledger.switchTo(character, () -> {
                leave(player);
                return PlayerSnapshot.capture(player);
            });
            outcome[0] = change.outcome();
            if (change.outcome() == CharacterLedger.Outcome.RESTORED) {
                PlayerSnapshot.apply(player, change.state());
            } else if (change.outcome() == CharacterLedger.Outcome.FRESH) {
                PlayerSnapshot.apply(player, new CompoundTag());
            }
        });
        return outcome[0];
    }

    /**
     * Après {@code /wipe} : les états des personnages effacés sont détruits et, si l'un d'eux était en cours, les
     * affaires actuelles aussi. Sans effet si c'est déjà fait.
     */
    public static void purge(ServerPlayer player, Collection<UUID> wiped) {
        if (!ledger(player).purge(wiped)) {
            return;
        }
        PlayerHold.suspend(player, () -> {
            leave(player);
            PlayerSnapshot.apply(player, new CompoundTag());
        });
    }

    /** La tenue d'un personnage du joueur, en cours ou rangé. */
    public static List<Worn> outfit(ServerPlayer player, UUID character) {
        CharacterLedger ledger = ledger(player);
        if (ledger.live().map(character::equals).orElse(true)) {
            // Sans garde-robe pour un joueur retiré (mort, générique de l'End) : rien à montrer, pas d'erreur.
            return player.getCapability(Wardrobe.CAPABILITY).map(Wardrobe::outfit).orElse(List.of());
        }
        return ledger.state(character)
                .map(state -> Wardrobe.outfitOf(state.getCompound("wardrobe")))
                .orElse(List.of());
    }

    private static CharacterLedger ledger(ServerPlayer player) {
        CompoundTag data = player.getPersistentData();
        if (!data.contains(Player.PERSISTED_NBT_TAG, Tag.TAG_COMPOUND)) {
            data.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        }
        return new CharacterLedger(data.getCompound(Player.PERSISTED_NBT_TAG));
    }

    /** Ferme ce qui est ouvert et descend de tout : ce qui est tenu au curseur ou en fabrication reste au personnage. */
    private static void leave(ServerPlayer player) {
        ItemStack carried = player.containerMenu.getCarried();
        player.containerMenu.setCarried(ItemStack.EMPTY);
        Clothes.give(player, carried);
        for (int slot = 0; slot < player.inventoryMenu.getCraftSlots().getContainerSize(); slot++) {
            Clothes.give(player, player.inventoryMenu.getCraftSlots().removeItemNoUpdate(slot));
        }
        if (player.containerMenu != player.inventoryMenu) {
            player.closeContainer();
        }
        player.stopRiding();
        if (player.isSleeping()) {
            player.stopSleeping();
        }
    }
}
