package fr.eriniumgroup.roleplay.character.state;

import fr.eriniumgroup.roleplay.core.Reference;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Le registre des états par personnage, rangé dans les données persistantes du joueur : un seul fichier, écrit d'un coup,
 * donc ni duplication ni perte après un arrêt brutal. Logique pure sur du NBT.
 *
 * <p>{@code erinium_roleplay:characters = {version:1, live:<personnage en cours>, states:{<id>: {...}}}}. Le personnage
 * en cours n'a pas d'état rangé : ses affaires sont celles du joueur.
 */
public final class CharacterLedger {

    public static final int VERSION = 1;
    public static final String KEY = Reference.MOD_ID + ":characters";

    public enum Outcome {
        /** Déjà en cours : rien ne change. */
        SAME,
        /** Aucun personnage en cours : les affaires actuelles deviennent les siennes. */
        ADOPTED,
        /** Son état rangé est à reprendre. */
        RESTORED,
        /** Personnage jamais joué : un état neuf. */
        FRESH,
        /** Registre illisible : on ne touche à rien. */
        BLOCKED
    }

    public record Switch(Outcome outcome, @Nullable CompoundTag state) {
    }

    private final CompoundTag persisted;

    /** @param persisted la donnée persistante du joueur ({@code PlayerPersisted}), modifiée en place */
    public CharacterLedger(CompoundTag persisted) {
        this.persisted = persisted;
    }

    /** Faux si le registre est d'une version plus récente ou abîmé : il n'est alors jamais modifié. */
    public boolean readable() {
        if (!persisted.contains(KEY)) {
            return true;
        }
        if (!persisted.contains(KEY, Tag.TAG_COMPOUND)) {
            return false;
        }
        CompoundTag tag = persisted.getCompound(KEY);
        return tag.getInt("version") == VERSION
                && (!tag.contains("live") || tag.hasUUID("live"))
                && (!tag.contains("states") || tag.contains("states", Tag.TAG_COMPOUND));
    }

    /** Le personnage dont les affaires sont sur le joueur. */
    public Optional<UUID> live() {
        if (!readable() || !persisted.getCompound(KEY).hasUUID("live")) {
            return Optional.empty();
        }
        return Optional.of(persisted.getCompound(KEY).getUUID("live"));
    }

    /** L'état rangé d'un personnage qui n'est pas en cours. */
    public Optional<CompoundTag> state(UUID character) {
        if (!readable()) {
            return Optional.empty();
        }
        CompoundTag states = persisted.getCompound(KEY).getCompound("states");
        String key = character.toString();
        return states.contains(key, Tag.TAG_COMPOUND) ? Optional.of(states.getCompound(key)) : Optional.empty();
    }

    /** Joueur d'avant le registre : sans personnage en cours, ses affaires actuelles vont à celui-ci. */
    public void adopt(UUID character) {
        if (readable() && live().isEmpty()) {
            write().putUUID("live", character);
        }
    }

    /**
     * Le personnage en cours n'existe plus sans avoir été effacé : après un arrêt brutal, les données du joueur sont plus
     * récentes que la liste des personnages. Ses affaires, qui sont sur le joueur, passent alors à {@code target}, à
     * moins que celui-ci ait déjà les siennes rangées. Vrai si elles lui sont passées.
     */
    public boolean adoptOrphan(UUID target, Collection<UUID> known, Collection<UUID> wiped) {
        Optional<UUID> current = live();
        if (current.isEmpty() || known.contains(current.get()) || wiped.contains(current.get())
                || state(target).isPresent()) {
            return false;
        }
        write().putUUID("live", target);
        return true;
    }

    /**
     * Passe au personnage {@code target}. {@code capture} range l'état du joueur ; elle n'est appelée que si un autre
     * personnage était en cours. L'état rendu n'est plus dans le registre : il n'en existe qu'un exemplaire.
     */
    public Switch switchTo(UUID target, Supplier<CompoundTag> capture) {
        if (!readable()) {
            return new Switch(Outcome.BLOCKED, null);
        }
        Optional<UUID> current = live();
        if (current.isEmpty()) {
            write().putUUID("live", target);
            return new Switch(Outcome.ADOPTED, null);
        }
        if (current.get().equals(target)) {
            return new Switch(Outcome.SAME, null);
        }
        CompoundTag state = capture.get();
        CompoundTag tag = write();
        CompoundTag states = tag.getCompound("states");
        states.put(current.get().toString(), state);
        String key = target.toString();
        CompoundTag stored = states.contains(key, Tag.TAG_COMPOUND) ? states.getCompound(key) : null;
        states.remove(key);
        tag.putUUID("live", target);
        return stored == null ? new Switch(Outcome.FRESH, null) : new Switch(Outcome.RESTORED, stored);
    }

    /**
     * Détruit les états des personnages effacés. Rend vrai, une seule fois, quand les affaires actuelles du joueur sont
     * à détruire aussi : le personnage en cours est effacé, ou le registre n'a jamais été écrit (joueur d'avant, dont
     * les affaires sont celles du personnage effacé).
     */
    public boolean purge(Collection<UUID> wiped) {
        if (wiped.isEmpty() || !readable()) {
            return false;
        }
        boolean never = !persisted.contains(KEY);
        Optional<UUID> current = live();
        CompoundTag tag = write();
        CompoundTag states = tag.getCompound("states");
        wiped.forEach(id -> states.remove(id.toString()));
        boolean destroy = never || current.map(wiped::contains).orElse(false);
        if (destroy) {
            tag.remove("live");
        }
        return destroy;
    }

    /** Le registre, créé au besoin, avec sa version et ses états. */
    private CompoundTag write() {
        if (!persisted.contains(KEY, Tag.TAG_COMPOUND)) {
            persisted.put(KEY, new CompoundTag());
        }
        CompoundTag tag = persisted.getCompound(KEY);
        tag.putInt("version", VERSION);
        if (!tag.contains("states", Tag.TAG_COMPOUND)) {
            tag.put("states", new CompoundTag());
        }
        return tag;
    }
}
