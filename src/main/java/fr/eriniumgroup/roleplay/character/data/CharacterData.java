package fr.eriniumgroup.roleplay.character.data;

import fr.eriniumgroup.roleplay.character.appearance.Appearance;
import fr.eriniumgroup.roleplay.character.logic.Identity;
import fr.eriniumgroup.roleplay.character.logic.IdentityRules;
import fr.eriniumgroup.roleplay.core.Reference;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.level.storage.LevelResource;

import javax.annotation.Nullable;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Les personnages du serveur, rangés par compte Minecraft, dans les données du monde principal. Lu et écrit sur le fil
 * serveur seulement.
 */
public final class CharacterData extends SavedData {

    public static final int VERSION = 1;
    public static final int MAX_SLOTS = 8;
    private static final String NAME = Reference.MOD_ID + "_characters";

    /** Un compte : ses emplacements et ses personnages. */
    public static final class Account {
        private int slots = 1;
        private final List<CharacterRecord> characters = new ArrayList<>();
        @Nullable
        private UUID active;
        /** Les personnages effacés : leurs états et leurs affaires sont à détruire chez le joueur. */
        private final Set<UUID> wiped = new LinkedHashSet<>();

        public Set<UUID> wiped() {
            return Collections.unmodifiableSet(wiped);
        }

        public int slots() {
            return slots;
        }

        public List<CharacterRecord> characters() {
            return List.copyOf(characters);
        }

        @Nullable
        public CharacterRecord active() {
            return active == null ? null : find(active);
        }

        @Nullable
        public CharacterRecord find(UUID id) {
            for (CharacterRecord record : characters) {
                if (record.id().equals(id)) {
                    return record;
                }
            }
            return null;
        }
    }

    private final Map<UUID, Account> accounts = new HashMap<>();
    private int cards;
    /** Des données d'une version plus récente du mod : gardées telles quelles, rien n'y est ajouté. */
    @Nullable
    private CompoundTag foreign;

    public static CharacterData get(MinecraftServer server) {
        return open(server.overworld().getDataStorage(), server.getWorldPath(LevelResource.ROOT).resolve("data").toFile());
    }

    /**
     * Les personnages rangés dans {@code folder}. Un fichier présent mais illisible n'est jamais remplacé par des données
     * vides : Minecraft rend alors {@code null}, comme pour un fichier absent.
     */
    public static CharacterData open(DimensionDataStorage storage, File folder) {
        CharacterData data = storage.get(CharacterData::load, NAME);
        if (data == null) {
            data = new CharacterData();
            if (new File(folder, NAME + ".dat").exists()) {
                Reference.LOGGER.error("Fichier des personnages illisible : la création est bloquée, le fichier n'est "
                        + "pas modifié.");
                data.foreign = new CompoundTag();
            }
            storage.set(NAME, data);
        }
        return data;
    }

    public static CharacterData load(CompoundTag tag) {
        CharacterData data = new CharacterData();
        if (tag.getInt("version") > VERSION) {
            Reference.LOGGER.error("Personnages écrits par une version plus récente du mod : la création est bloquée, "
                    + "les données ne sont pas modifiées.");
            data.foreign = tag.copy();
            return data;
        }
        try {
            data.read(tag);
            return data;
        } catch (RuntimeException e) {
            Reference.LOGGER.error("Personnages illisibles : la création est bloquée, les données ne sont pas modifiées.", e);
            CharacterData blocked = new CharacterData();
            blocked.foreign = tag.copy();
            return blocked;
        }
    }

    private void read(CompoundTag tag) {
        cards = tag.getInt("cards");
        for (Tag element : tag.getList("accounts", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) element;
            Account account = account(entry.getUUID("account"));
            account.slots = Math.max(1, Math.min(MAX_SLOTS, entry.getInt("slots")));
            for (Tag character : entry.getList("characters", Tag.TAG_COMPOUND)) {
                account.characters.add(CharacterRecord.load((CompoundTag) character));
            }
            if (entry.hasUUID("active")) {
                account.active = entry.getUUID("active");
            }
            for (Tag erased : entry.getList("wiped", Tag.TAG_COMPOUND)) {
                account.wiped.add(((CompoundTag) erased).getUUID("id"));
            }
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        if (foreign != null) {
            return foreign.copy();
        }
        tag.putInt("version", VERSION);
        tag.putInt("cards", cards);
        ListTag list = new ListTag();
        accounts.forEach((id, account) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("account", id);
            entry.putInt("slots", account.slots);
            ListTag characters = new ListTag();
            account.characters.forEach(record -> characters.add(record.save()));
            entry.put("characters", characters);
            if (account.active != null) {
                entry.putUUID("active", account.active);
            }
            if (!account.wiped.isEmpty()) {
                ListTag wiped = new ListTag();
                account.wiped.forEach(erased -> {
                    CompoundTag element = new CompoundTag();
                    element.putUUID("id", erased);
                    wiped.add(element);
                });
                entry.put("wiped", wiped);
            }
            list.add(entry);
        });
        tag.put("accounts", list);
        return tag;
    }

    public boolean blocked() {
        return foreign != null;
    }

    /** Des données gardées telles quelles ne sont jamais écrites. */
    @Override
    public void setDirty(boolean dirty) {
        if (foreign == null) {
            super.setDirty(dirty);
        }
    }

    /** Vrai tant qu'un personnage porte ce numéro de carte avec cette identité. */
    public boolean issued(String cardNumber, String firstName, String lastName, String birthDate) {
        return accounts.values().stream().flatMap(account -> account.characters.stream())
                .anyMatch(record -> record.cardNumber().equals(cardNumber)
                        && record.identity().firstName().equals(firstName)
                        && record.identity().lastName().equals(lastName)
                        && record.identity().birthDate().equals(birthDate));
    }

    public Account account(UUID id) {
        return accounts.computeIfAbsent(id, key -> new Account());
    }

    public boolean nameTaken(Identity identity) {
        String key = IdentityRules.nameKey(identity.firstName(), identity.lastName());
        return accounts.values().stream().flatMap(account -> account.characters.stream())
                .anyMatch(record -> IdentityRules.nameKey(record.identity().firstName(), record.identity().lastName())
                        .equals(key));
    }

    /** Ajoute un personnage et le rend actif. L'appelant a vérifié l'identité, le nom et la place libre. */
    public CharacterRecord create(UUID accountId, Identity identity, Appearance appearance, long now) {
        cards++;
        CharacterRecord record = new CharacterRecord(UUID.randomUUID(), identity, appearance,
                String.format("ER-%06d", cards), now);
        Account account = account(accountId);
        account.characters.add(record);
        account.active = record.id();
        setDirty();
        return record;
    }

    public void select(UUID accountId, UUID character) {
        account(accountId).active = character;
        setDirty();
    }

    public void replace(UUID accountId, CharacterRecord record) {
        Account account = account(accountId);
        account.characters.replaceAll(old -> old.id().equals(record.id()) ? record : old);
        setDirty();
    }

    /** Efface les personnages d'un compte et rend les numéros de leurs cartes ; les emplacements restent. */
    public List<String> wipe(UUID accountId) {
        Account account = account(accountId);
        List<String> numbers = account.characters.stream().map(CharacterRecord::cardNumber).toList();
        account.characters.forEach(record -> account.wiped.add(record.id()));
        account.characters.clear();
        account.active = null;
        setDirty();
        return numbers;
    }

    public void setSlots(UUID accountId, int slots) {
        account(accountId).slots = Math.max(1, Math.min(MAX_SLOTS, slots));
        setDirty();
    }
}
