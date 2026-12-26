package fr.eriniumgroup.roleplay.character.clothing;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/** Une pièce portée ou désignée : son identifiant ({@code haut/pull_marin}) et l'indice de son coloris. */
public record Worn(String piece, int variant) {

    /** Longueur maximale d'un identifiant de pièce, sur le réseau. */
    public static final int MAX_ID = 64;

    /** Une tenue pour une page ou une carte : {@code [{"piece": …, "variant": …}]}. */
    public static JsonArray toJson(List<Worn> outfit) {
        JsonArray array = new JsonArray();
        for (Worn worn : outfit) {
            JsonObject json = new JsonObject();
            json.addProperty("piece", worn.piece());
            json.addProperty("variant", worn.variant());
            array.add(json);
        }
        return array;
    }

    /** L'inverse de {@link #toJson} ; une entrée abîmée est ignorée. */
    public static List<Worn> fromJson(@Nullable JsonElement json) {
        List<Worn> outfit = new ArrayList<>();
        if (json != null && json.isJsonArray()) {
            for (JsonElement element : json.getAsJsonArray()) {
                if (element.isJsonObject()) {
                    JsonObject entry = element.getAsJsonObject();
                    JsonElement piece = entry.get("piece");
                    JsonElement variant = entry.get("variant");
                    if (piece != null && piece.isJsonPrimitive() && piece.getAsJsonPrimitive().isString()) {
                        boolean numbered = variant != null && variant.isJsonPrimitive()
                                && variant.getAsJsonPrimitive().isNumber();
                        outfit.add(new Worn(piece.getAsString(), numbered ? variant.getAsInt() : 0));
                    }
                }
            }
        }
        return List.copyOf(outfit);
    }
}
