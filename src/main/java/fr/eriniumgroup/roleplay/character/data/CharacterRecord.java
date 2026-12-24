package fr.eriniumgroup.roleplay.character.data;

import com.google.gson.JsonObject;
import fr.eriniumgroup.roleplay.character.appearance.Appearance;
import fr.eriniumgroup.roleplay.character.appearance.Catalog;
import fr.eriniumgroup.roleplay.character.logic.Identity;
import net.minecraft.nbt.CompoundTag;

import java.util.UUID;

/** Un personnage : son identité, son apparence et le numéro de sa carte. */
public record CharacterRecord(UUID id, Identity identity, Appearance appearance, String cardNumber, long createdAt) {

    public CharacterRecord withAppearance(Appearance next) {
        return new CharacterRecord(id, identity, next, cardNumber, createdAt);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("id", id);
        writeIdentity(tag);
        tag.putString("appearance", appearance.toJson().toString());
        tag.putString("number", cardNumber);
        tag.putLong("created", createdAt);
        return tag;
    }

    /** Les champs d'identité, partagés avec l'objet carte. */
    public void writeIdentity(CompoundTag tag) {
        tag.putString("first_name", identity.firstName());
        tag.putString("last_name", identity.lastName());
        tag.putString("birth_date", identity.birthDate());
        tag.putString("birth_place", identity.birthPlace());
        tag.putInt("height", identity.height());
    }

    /**
     * Une apparence illisible donne celle de départ plutôt qu'un personnage perdu ; une pièce disparue du pack est
     * remplacée.
     */
    public static CharacterRecord load(CompoundTag tag) {
        Catalog catalog = Catalog.get();
        Appearance appearance = Appearance.parse(tag.getString("appearance")).map(catalog::normalize)
                .orElseGet(() -> catalog.initial(Catalog.SEXES.get(0)));
        return new CharacterRecord(tag.getUUID("id"), new Identity(tag.getString("first_name"),
                tag.getString("last_name"), tag.getString("birth_date"), tag.getString("birth_place"),
                tag.getInt("height")), appearance, tag.getString("number"), tag.getLong("created"));
    }

    /** Ce que le client en lit : pages et carte. */
    public JsonObject toJson() {
        JsonObject json = new JsonObject();
        json.addProperty("id", id.toString());
        json.addProperty("first_name", identity.firstName());
        json.addProperty("last_name", identity.lastName());
        json.addProperty("birth_date", identity.birthDate());
        json.addProperty("birth_place", identity.birthPlace());
        json.addProperty("height", identity.height());
        json.addProperty("number", cardNumber);
        json.add("appearance", appearance.toJson());
        return json;
    }
}
