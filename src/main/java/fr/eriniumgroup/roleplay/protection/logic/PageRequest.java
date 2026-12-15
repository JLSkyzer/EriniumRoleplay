package fr.eriniumgroup.roleplay.protection.logic;

import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import java.io.IOException;
import java.io.StringReader;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Une demande de la page : un objet JSON plat, des chaînes seulement. Lu jeton par jeton, donc sans récursion ; tout ce
 * qui sort de cette forme est refusé.
 */
public record PageRequest(Action action, String monde, String region, Map<String, String> args) {
    public static final int MAX_LENGTH = 4096;
    public static final int MAX_VALUE = 512;

    public enum Action {
        OPEN, CLOSE, SELECT, CREATE, DELETE, REDEFINE, PRIORITY, PARENT, ADD_PERSON, REMOVE_PERSON, FLAG, OWNER_ACCESS,
        TELEPORT
    }

    public static Optional<PageRequest> parse(String json) {
        if (json == null || json.length() > MAX_LENGTH) {
            return Optional.empty();
        }
        Map<String, String> values = new LinkedHashMap<>();
        try (JsonReader reader = new JsonReader(new StringReader(json))) {
            reader.beginObject();
            while (reader.hasNext()) {
                String name = reader.nextName();
                if (reader.peek() != JsonToken.STRING) {
                    return Optional.empty();
                }
                String value = reader.nextString();
                if (value.length() > MAX_VALUE) {
                    return Optional.empty();
                }
                values.put(name, value);
            }
            reader.endObject();
            if (reader.peek() != JsonToken.END_DOCUMENT) {
                return Optional.empty();
            }
        } catch (IOException | IllegalStateException e) {
            return Optional.empty();
        }
        String wanted = values.remove("a");
        for (Action action : Action.values()) {
            if (action.name().toLowerCase(Locale.ROOT).equals(wanted)) {
                String monde = values.remove("monde");
                String region = values.remove("region");
                return Optional.of(new PageRequest(action, monde == null ? "" : monde, region == null ? "" : region,
                        Map.copyOf(values)));
            }
        }
        return Optional.empty();
    }
}
