package fr.eriniumgroup.roleplay.character.appearance;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * L'apparence d'un personnage : des identifiants du catalogue et des couleurs {@code #RRGGBB}. Quelques centaines
 * d'octets en JSON ; c'est tout ce que le serveur garde et envoie, le client compose les images.
 *
 * @param sex     {@code m} ou {@code f}
 * @param streaks couleur des mèches, vide : aucune
 * @param hair    identifiant de la coiffure, vide : crâne nu (de même pour {@code beard} et {@code mustache})
 * @param gray    grisonnement, de 0 à 100
 * @param details détails de peau activés
 */
public record Appearance(String sex, String body, String skin, String eyes, String iris, String nose, String mouth,
                         String brows, String hair, String hairColor, int gray, String streaks, String beard,
                         String mustache, List<String> details, String underwear, String underwearColor) {

    /** Au-delà, ce n'est pas une apparence : rien n'est analysé. */
    public static final int MAX_JSON = 2048;

    public Appearance {
        details = List.copyOf(details);
    }

    public JsonObject toJson() {
        JsonObject json = new JsonObject();
        json.addProperty("sex", sex);
        json.addProperty("body", body);
        json.addProperty("skin", skin);
        json.addProperty("eyes", eyes);
        json.addProperty("iris", iris);
        json.addProperty("nose", nose);
        json.addProperty("mouth", mouth);
        json.addProperty("brows", brows);
        json.addProperty("hair", hair);
        json.addProperty("hair_color", hairColor);
        json.addProperty("gray", gray);
        json.addProperty("streaks", streaks);
        json.addProperty("beard", beard);
        json.addProperty("mustache", mustache);
        JsonArray list = new JsonArray();
        details.forEach(list::add);
        json.add("details", list);
        json.addProperty("underwear", underwear);
        json.addProperty("underwear_color", underwearColor);
        return json;
    }

    /** Vide si le texte n'est pas une apparence complète ; les valeurs se jugent ensuite par {@link Catalog}. */
    public static Optional<Appearance> parse(String text) {
        if (text == null || text.length() > MAX_JSON) {
            return Optional.empty();
        }
        try {
            return fromJson(JsonParser.parseString(text).getAsJsonObject());
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    public static Optional<Appearance> fromJson(JsonObject json) {
        try {
            List<String> details = new ArrayList<>();
            for (JsonElement detail : json.getAsJsonArray("details")) {
                details.add(string(detail));
                if (details.size() > 16) {
                    return Optional.empty();
                }
            }
            return Optional.of(new Appearance(text(json, "sex"), text(json, "body"), text(json, "skin"),
                    text(json, "eyes"), text(json, "iris"), text(json, "nose"), text(json, "mouth"), text(json, "brows"),
                    text(json, "hair"), text(json, "hair_color"), json.get("gray").getAsInt(), text(json, "streaks"),
                    text(json, "beard"), text(json, "mustache"), details, text(json, "underwear"),
                    text(json, "underwear_color")));
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    private static String text(JsonObject json, String key) {
        return string(json.get(key));
    }

    private static String string(JsonElement element) {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("texte attendu");
        }
        return element.getAsString();
    }
}
