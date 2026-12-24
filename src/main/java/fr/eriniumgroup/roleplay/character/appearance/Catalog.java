package fr.eriniumgroup.roleplay.character.appearance;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.eriniumgroup.roleplay.core.Reference;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

/**
 * Ce qu'on peut choisir pour une apparence, lu dans {@code assets/erinium_roleplay/appearance/catalog.json} (produit par
 * {@code tools/Convertir-Apparence.py}). Le serveur et le client lisent le même fichier : le serveur pour valider, le
 * client pour composer.
 */
public final class Catalog {

    /** Racine des ressources d'apparence, sur le chemin de classes du mod. */
    public static final String ROOT = "/assets/" + Reference.MOD_ID + "/appearance/";
    public static final List<String> SEXES = List.of("m", "f");
    private static final int FORMAT = 1;

    /** Un calque du skin : son image (sans extension, sous {@link #ROOT}) et la façon de le teinter. */
    public record Layer(String file, String tint) {
    }

    /** Une option d'une catégorie ; un sexe absent de {@code layers} ne se la voit pas proposer. */
    public record Option(String id, Map<String, List<Layer>> layers) {
    }

    /** Une coiffure, une barbe ou une moustache ; {@code slot} vaut {@code hair}, {@code beard} ou {@code mustache}. */
    public record Hair(String id, String slot, Set<String> sexes) {
    }

    private static volatile Catalog loaded;

    private final List<String> order;
    private final Map<String, List<Option>> options;
    private final List<Hair> hair;
    private final Map<String, List<String>> palettes;

    private Catalog(List<String> order, Map<String, List<Option>> options, List<Hair> hair,
                    Map<String, List<String>> palettes) {
        this.order = order;
        this.options = options;
        this.hair = hair;
        this.palettes = palettes;
    }

    /** Le catalogue du mod, lu une fois. */
    public static Catalog get() {
        Catalog current = loaded;
        if (current == null) {
            try (InputStream in = Catalog.class.getResourceAsStream(ROOT + "catalog.json")) {
                if (in == null) {
                    throw new IllegalStateException("catalogue d'apparence absent du mod");
                }
                try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                    current = read(JsonParser.parseReader(reader).getAsJsonObject());
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            loaded = current;
        }
        return current;
    }

    public static Catalog read(JsonObject json) {
        if (json.get("format").getAsInt() != FORMAT) {
            throw new IllegalStateException("format de catalogue inconnu");
        }
        List<String> order = strings(json.get("order"));
        Map<String, List<Option>> options = new LinkedHashMap<>();
        for (String category : order) {
            List<Option> list = new ArrayList<>();
            for (JsonElement element : json.getAsJsonArray(category)) {
                JsonObject option = element.getAsJsonObject();
                Map<String, List<Layer>> layers = new LinkedHashMap<>();
                for (Map.Entry<String, JsonElement> sex : option.getAsJsonObject("layers").entrySet()) {
                    List<Layer> files = new ArrayList<>();
                    for (JsonElement layer : sex.getValue().getAsJsonArray()) {
                        JsonObject l = layer.getAsJsonObject();
                        files.add(new Layer(l.get("file").getAsString(), l.get("tint").getAsString()));
                    }
                    layers.put(sex.getKey(), List.copyOf(files));
                }
                list.add(new Option(option.get("id").getAsString(), layers));
            }
            options.put(category, List.copyOf(list));
        }
        List<Hair> hair = new ArrayList<>();
        for (JsonElement element : json.getAsJsonArray("hair")) {
            JsonObject h = element.getAsJsonObject();
            hair.add(new Hair(h.get("id").getAsString(), h.get("slot").getAsString(), Set.copyOf(strings(h.get("sexes")))));
        }
        Map<String, List<String>> palettes = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> palette : json.getAsJsonObject("palettes").entrySet()) {
            palettes.put(palette.getKey(), strings(palette.getValue()));
        }
        return new Catalog(order, options, List.copyOf(hair), palettes);
    }

    private static List<String> strings(JsonElement array) {
        List<String> list = new ArrayList<>();
        array.getAsJsonArray().forEach(element -> list.add(element.getAsString()));
        return List.copyOf(list);
    }

    /** Les catégories de calques, dans l'ordre de pose. */
    public List<String> order() {
        return order;
    }

    public List<Option> options(String category) {
        return options.getOrDefault(category, List.of());
    }

    /** Les identifiants proposés à ce sexe dans une catégorie, le défaut en tête. */
    public List<String> ids(String category, String sex) {
        return options(category).stream().filter(o -> o.layers().containsKey(sex)).map(Option::id).toList();
    }

    public List<String> hairIds(String slot, String sex) {
        return hair.stream().filter(h -> h.slot().equals(slot) && h.sexes().contains(sex)).map(Hair::id).toList();
    }

    public List<Hair> allHair() {
        return hair;
    }

    /** {@code skin}, {@code hair}, {@code iris} ou {@code cloth}. */
    public List<String> palette(String name) {
        return palettes.getOrDefault(name, List.of());
    }

    /** Le premier défaut d'une apparence demandée : le nom du champ refusé, vide si tout est permis. */
    public Optional<String> problem(Appearance a) {
        if (!SEXES.contains(a.sex())) {
            return Optional.of("sex");
        }
        Appearance fixed = normalize(a);
        String[] names = {"body", "skin", "eyes", "iris", "nose", "mouth", "brows", "hair", "hair_color", "gray",
                "streaks", "beard", "mustache", "details", "underwear", "underwear_color"};
        Object[] given = values(a);
        Object[] allowed = values(fixed);
        for (int i = 0; i < names.length; i++) {
            if (!given[i].equals(allowed[i])) {
                return Optional.of(names[i]);
            }
        }
        return Optional.empty();
    }

    private static Object[] values(Appearance a) {
        return new Object[]{a.body(), a.skin(), a.eyes(), a.iris(), a.nose(), a.mouth(), a.brows(), a.hair(),
                a.hairColor(), a.gray(), a.streaks(), a.beard(), a.mustache(), a.details(), a.underwear(),
                a.underwearColor()};
    }

    /**
     * La même apparence, chaque valeur inconnue remplacée par le défaut : une coiffure retirée du pack ne casse pas un
     * personnage déjà créé.
     */
    public Appearance normalize(Appearance a) {
        String sex = SEXES.contains(a.sex()) ? a.sex() : SEXES.get(0);
        List<String> detailIds = ids("details", sex);
        return new Appearance(sex,
                pick(a.body(), ids("body", sex)),
                pick(a.skin(), palette("skin")),
                pick(a.eyes(), ids("eyes", sex)),
                pick(a.iris(), palette("iris")),
                pick(a.nose(), ids("nose", sex)),
                pick(a.mouth(), ids("mouth", sex)),
                pick(a.brows(), ids("brows", sex)),
                optional(a.hair(), hairIds("hair", sex)),
                pick(a.hairColor(), palette("hair")),
                Math.max(0, Math.min(100, a.gray())),
                optional(a.streaks(), palette("hair")),
                optional(a.beard(), hairIds("beard", sex)),
                optional(a.mustache(), hairIds("mustache", sex)),
                detailIds.stream().filter(a.details()::contains).toList(),
                pick(a.underwear(), ids("underwear", sex)),
                pick(a.underwearColor(), palette("cloth")));
    }

    private static String pick(String value, List<String> allowed) {
        // Une catégorie vide (pack mal préparé) laisse la pièce absente au lieu de faire planter la lecture.
        return allowed.isEmpty() ? "" : allowed.contains(value) ? value : allowed.get(0);
    }

    /** Vide est permis (aucune coiffure, pas de mèches). */
    private static String optional(String value, List<String> allowed) {
        return allowed.contains(value) ? value : "";
    }

    /** L'apparence de départ d'un sexe. */
    public Appearance initial(String sex) {
        List<String> hairs = hairIds("hair", sex);
        return normalize(new Appearance(sex, "", "", "", "", "", "", "", hairs.isEmpty() ? "" : hairs.get(0), "", 0, "",
                "", "", List.of(), "", ""));
    }

    /** Une apparence au hasard, plausible : peu de cheveux gris, des mèches et des détails rares. */
    public Appearance random(String sex, Random random) {
        List<String> details = ids("details", sex).stream().filter(d -> random.nextInt(5) == 0).toList();
        List<String> hairs = hairIds("hair", sex);
        List<String> beards = hairIds("beard", sex);
        List<String> mustaches = hairIds("mustache", sex);
        return normalize(new Appearance(sex, any(ids("body", sex), random), any(palette("skin"), random),
                any(ids("eyes", sex), random), any(palette("iris"), random), any(ids("nose", sex), random),
                any(ids("mouth", sex), random), any(ids("brows", sex), random),
                hairs.isEmpty() ? "" : any(hairs, random),
                // Les couleurs naturelles sont en tête de palette.
                palette("hair").get(random.nextInt(Math.min(9, palette("hair").size()))),
                random.nextInt(8) == 0 ? random.nextInt(70) : 0, "",
                !beards.isEmpty() && random.nextInt(3) == 0 ? any(beards, random) : "",
                !mustaches.isEmpty() && random.nextInt(8) == 0 ? any(mustaches, random) : "",
                details, any(ids("underwear", sex), random), any(palette("cloth"), random)));
    }

    private static String any(List<String> list, Random random) {
        return list.get(random.nextInt(list.size()));
    }
}
