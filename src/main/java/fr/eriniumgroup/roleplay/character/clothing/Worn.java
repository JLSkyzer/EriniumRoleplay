package fr.eriniumgroup.roleplay.character.clothing;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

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
}
