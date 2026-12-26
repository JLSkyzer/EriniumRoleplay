package fr.eriniumgroup.roleplay.character.clothing;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.eriniumgroup.roleplay.core.Reference;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Les vêtements du mod, lus dans {@code assets/erinium_roleplay/clothing/catalog.json} (produit par
 * {@code tools/Convertir-Vetements.py}). Le serveur et le client lisent le même fichier.
 */
public final class ClothingCatalog {

    /** Racine des ressources de vêtements, sur le chemin de classes du mod. */
    public static final String ROOT = "/assets/" + Reference.MOD_ID + "/clothing/";
    private static final int VERSION = 1;

    /** Un coloris conseillé : la clé de son nom et ses couleurs, une par zone. */
    public record Variant(String key, List<String> colors) {
    }

    /** Les cheveux sous la pièce : gardés, cachés, ou coupés au-dessus de {@code y} et plaqués à {@code k} du crâne. */
    public record HairRule(Mode mode, double y, double k) {
        public enum Mode {
            KEEP,
            HIDE,
            CUT
        }

        public static final HairRule KEEP = new HairRule(Mode.KEEP, 0, 0);
        public static final HairRule HIDE = new HairRule(Mode.HIDE, 0, 0);
    }

    /** Le pan avant le plus long d'une jupe et son évasement, pour la loi de rendu ; {@code null} sans jupe. */
    public record Skirt(double bottom, double flare) {
    }

    /**
     * Une pièce. {@code occupies} : emplacements pris en plus ; {@code hides} : emplacements portés mais plus dessinés ;
     * {@code incompatible} : emplacements refusés ; {@code conflicts} : pièces refusées ; {@code over} : ceinture de
     * mode, qu'un haut ne cache pas.
     */
    public record Piece(String id, ClothingSlot slot, Set<ClothingSlot> occupies, List<String> sexes,
                        List<String> materials, List<Variant> variants, HairRule hair, Set<ClothingSlot> hides,
                        Set<ClothingSlot> incompatible, Set<String> conflicts, boolean over, boolean hidesUnderwear,
                        List<String> files, @Nullable Skirt skirt) {

        /** La clé de traduction du nom de la pièce (fichiers de langue générés). */
        public String nameKey() {
            return "clothing.erinium_roleplay.piece." + id.replace('/', '.');
        }

        /** Le dossier de ses images et de sa géométrie, sur le chemin de classes. */
        public String folder() {
            return ROOT + "pieces/" + id + "/";
        }

        /** L'image de l'objet dans ce coloris, sous {@code assets/erinium_roleplay/}. */
        public String iconPath(int variant) {
            return "clothing/icons/" + id + "/" + clampVariant(variant) + ".png";
        }

        /** L'indice de coloris ramené dans les bornes. */
        public int clampVariant(int variant) {
            return variant >= 0 && variant < variants.size() ? variant : 0;
        }
    }

    /** Une tenue complète, telle que numérotée sur les planches du pack ({@code T1}…). */
    public record Outfit(String id, List<String> sexes, List<Worn> pieces) {

        public String nameKey() {
            return "clothing.erinium_roleplay.outfit." + id;
        }
    }

    private static volatile ClothingCatalog loaded;

    private final Map<String, Piece> pieces;
    private final Map<String, Outfit> outfits;

    private ClothingCatalog(Map<String, Piece> pieces, Map<String, Outfit> outfits) {
        this.pieces = pieces;
        this.outfits = outfits;
    }

    /** Le catalogue du mod, lu une fois. */
    public static ClothingCatalog get() {
        ClothingCatalog current = loaded;
        if (current == null) {
            try (InputStream in = ClothingCatalog.class.getResourceAsStream(ROOT + "catalog.json")) {
                if (in == null) {
                    throw new IllegalStateException("catalogue de vêtements absent du mod");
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

    public static ClothingCatalog read(JsonObject json) {
        if (json.get("version").getAsInt() != VERSION) {
            throw new IllegalStateException("version de catalogue de vêtements inconnue");
        }
        for (JsonElement element : json.getAsJsonArray("slots")) {
            JsonObject s = element.getAsJsonObject();
            ClothingSlot slot = slot(s.get("id").getAsString());
            if (slot.rank() != s.get("rank").getAsInt()) {
                throw new IllegalStateException("rang inattendu pour l'emplacement " + slot.id());
            }
        }
        Map<String, Piece> pieces = new LinkedHashMap<>();
        for (JsonElement element : json.getAsJsonArray("pieces")) {
            Piece piece = readPiece(element.getAsJsonObject());
            if (piece.id().length() > Worn.MAX_ID || pieces.put(piece.id(), piece) != null) {
                throw new IllegalStateException("identifiant de pièce refusé : " + piece.id());
            }
        }
        Map<String, Outfit> outfits = new LinkedHashMap<>();
        for (JsonElement element : json.getAsJsonArray("outfits")) {
            JsonObject o = element.getAsJsonObject();
            List<Worn> worn = new ArrayList<>();
            for (JsonElement entry : o.getAsJsonArray("pieces")) {
                JsonObject w = entry.getAsJsonObject();
                worn.add(new Worn(w.get("piece").getAsString(), w.get("variant").getAsInt()));
            }
            Outfit outfit = new Outfit(o.get("id").getAsString(), strings(o.get("sexes")), List.copyOf(worn));
            outfits.put(outfit.id(), outfit);
        }
        return new ClothingCatalog(pieces, outfits);
    }

    private static Piece readPiece(JsonObject p) {
        String id = p.get("id").getAsString();
        List<Variant> variants = new ArrayList<>();
        for (JsonElement element : p.getAsJsonArray("variants")) {
            JsonObject v = element.getAsJsonObject();
            variants.add(new Variant(v.get("key").getAsString(), strings(v.get("colors"))));
        }
        if (variants.isEmpty()) {
            throw new IllegalStateException("pièce sans coloris : " + id);
        }
        Skirt skirt = null;
        if (p.has("skirt")) {
            JsonObject s = p.getAsJsonObject("skirt");
            skirt = new Skirt(s.get("bottom").getAsDouble(), s.get("flare").getAsDouble());
        }
        return new Piece(id, slot(p.get("slot").getAsString()), slots(p.get("occupies")), strings(p.get("sexes")),
                strings(p.get("materials")), List.copyOf(variants), hair(p.get("hair")), slots(p.get("hides")),
                slots(p.get("incompatible")), Set.copyOf(strings(p.get("conflicts"))),
                p.get("over").getAsBoolean(), p.get("hidesUnderwear").getAsBoolean(), strings(p.get("files")), skirt);
    }

    private static HairRule hair(JsonElement element) {
        if (element.isJsonPrimitive()) {
            return switch (element.getAsString()) {
                case "keep" -> HairRule.KEEP;
                case "hide" -> HairRule.HIDE;
                default -> throw new IllegalStateException("règle de cheveux inconnue : " + element.getAsString());
            };
        }
        var cut = element.getAsJsonObject().getAsJsonArray("cut");
        return new HairRule(HairRule.Mode.CUT, cut.get(0).getAsDouble(), cut.get(1).getAsDouble());
    }

    private static ClothingSlot slot(String id) {
        ClothingSlot slot = ClothingSlot.byId(id);
        if (slot == null) {
            throw new IllegalStateException("emplacement inconnu : " + id);
        }
        return slot;
    }

    private static Set<ClothingSlot> slots(JsonElement array) {
        Set<ClothingSlot> set = EnumSet.noneOf(ClothingSlot.class);
        strings(array).forEach(id -> set.add(slot(id)));
        return java.util.Collections.unmodifiableSet(set);
    }

    private static List<String> strings(JsonElement array) {
        List<String> list = new ArrayList<>();
        array.getAsJsonArray().forEach(element -> list.add(element.getAsString()));
        return List.copyOf(list);
    }

    public Optional<Piece> piece(String id) {
        return Optional.ofNullable(pieces.get(id));
    }

    /** Toutes les pièces, dans l'ordre du catalogue. */
    public List<Piece> pieces() {
        return List.copyOf(pieces.values());
    }

    public Optional<Outfit> outfit(String id) {
        return Optional.ofNullable(outfits.get(id));
    }

    public List<Outfit> outfits() {
        return List.copyOf(outfits.values());
    }
}
