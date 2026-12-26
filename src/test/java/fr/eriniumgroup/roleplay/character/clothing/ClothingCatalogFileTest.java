package fr.eriniumgroup.roleplay.character.clothing;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.eriniumgroup.roleplay.character.clothing.ClothingCatalog.Outfit;
import fr.eriniumgroup.roleplay.character.clothing.ClothingCatalog.Piece;
import fr.eriniumgroup.roleplay.character.clothing.logic.WearRules;
import fr.eriniumgroup.roleplay.lang.LangFiles;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Le vrai catalogue, produit par {@code tools/Convertir-Vetements.py}, tel qu'il part dans le jar. */
class ClothingCatalogFileTest {

    private final ClothingCatalog catalog = ClothingCatalog.get();

    @Test
    void everySlotHasPieces() {
        Set<ClothingSlot> slots = catalog.pieces().stream().map(Piece::slot).collect(Collectors.toSet());
        assertEquals(Set.of(ClothingSlot.values()), slots);
    }

    /** Une faute de frappe dans un conflit ne refuserait jamais rien, sans le dire. */
    @Test
    void conflictsNameExistingPieces() {
        List<String> unknown = new ArrayList<>();
        catalog.pieces().forEach(piece -> piece.conflicts().stream()
                .filter(other -> catalog.piece(other).isEmpty())
                .forEach(other -> unknown.add(piece.id() + " -> " + other)));
        assertEquals(List.of(), unknown);
    }

    @Test
    void everyOutfitCanBeWornByEachOfItsSexes() {
        List<String> refused = new ArrayList<>();
        for (Outfit outfit : catalog.outfits()) {
            for (String sex : outfit.sexes()) {
                dress(outfit.id() + " (" + sex + ")", sex, outfit.pieces(), refused);
            }
        }
        assertEquals(List.of(), refused);
    }

    @Test
    void theDefaultStartingOutfitCanBeWorn() {
        List<String> refused = new ArrayList<>();
        List<Worn> start = ClothingConfig.DEFAULT_START.stream()
                .map(entry -> entry.split("#"))
                .map(parts -> new Worn(parts[0], Integer.parseInt(parts[1])))
                .toList();
        for (String sex : List.of("m", "f")) {
            dress(sex, sex, start, refused);
        }
        assertEquals(List.of(), refused);
    }

    @Test
    void bothLanguagesNameEverySlotPieceColourAndOutfit() throws IOException {
        Set<String> needed = new TreeSet<>();
        for (ClothingSlot slot : ClothingSlot.values()) {
            needed.add(slot.nameKey());
        }
        catalog.pieces().forEach(piece -> {
            needed.add(piece.nameKey());
            piece.variants().forEach(variant -> needed.add(variant.key()));
        });
        catalog.outfits().forEach(outfit -> needed.add(outfit.nameKey()));
        for (String language : List.of("fr_fr", "en_us")) {
            JsonObject texts = generated(language);
            Set<String> missing = new TreeSet<>(needed);
            missing.removeIf(key -> texts.has(key) && !texts.get(key).getAsString().isBlank());
            assertEquals(Set.of(), missing, language);
        }
    }

    /** Les textes écrits à la main que le code compose : un refus par raison. */
    @Test
    void everyRefusalHasAText() throws IOException {
        for (String language : List.of("fr_fr", "en_us")) {
            Map<String, String> texts = LangFiles.load(language);
            for (WearRules.Reason reason : WearRules.Reason.values()) {
                String key = new WearRules.Refusal(reason, null).key();
                assertTrue(texts.containsKey(key), language + " : " + key);
            }
        }
    }

    private void dress(String label, String sex, List<Worn> pieces, List<String> refused) {
        Map<ClothingSlot, Piece> worn = new EnumMap<>(ClothingSlot.class);
        for (Worn entry : pieces) {
            Piece piece = catalog.piece(entry.piece()).orElse(null);
            if (piece == null || entry.variant() < 0 || entry.variant() >= piece.variants().size()) {
                refused.add(label + " : inconnu " + entry);
                continue;
            }
            if (worn.containsKey(piece.slot())) {
                refused.add(label + " : deux pièces en " + piece.slot().id());
                continue;
            }
            WearRules.canWear(worn, piece, piece.slot(), sex)
                    .ifPresent(refusal -> refused.add(label + " : " + piece.id() + " " + refusal.reason()));
            worn.put(piece.slot(), piece);
        }
    }

    private static JsonObject generated(String language) throws IOException {
        String path = "/assets/erinium_roleplay_clothing/lang/" + language + ".json";
        try (InputStream in = ClothingCatalogFileTest.class.getResourceAsStream(path)) {
            assertTrue(in != null, "fichier absent : " + path);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
