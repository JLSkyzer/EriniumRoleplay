package fr.eriniumgroup.roleplay.character.clothing.look;

import fr.eriniumgroup.roleplay.character.appearance.Cuboids;
import fr.eriniumgroup.roleplay.character.clothing.ClothingCatalog;
import fr.eriniumgroup.roleplay.character.clothing.ClothingSlot;
import fr.eriniumgroup.roleplay.character.clothing.Worn;
import fr.eriniumgroup.roleplay.character.clothing.logic.WearRules;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tout ce qu'une tenue change à l'aspect d'un joueur, calculé une fois par tenue : les calques à peindre sur la peau, les
 * sous-vêtements, les cheveux sous un chapeau, la loi des jupes et les volumes à dessiner.
 *
 * @param layers  les pièces dessinées, par rang croissant sur la peau
 * @param hairCut {@code {y, k}} de la coupe sous un chapeau, ou {@code null}
 */
public record Look(List<Worn> worn, List<Layer> layers, boolean hidesUnderwear, boolean bareWaist, boolean hideHair,
                   @Nullable double[] hairCut, @Nullable SkirtLaw skirt, List<Volume> volumes) {

    /** Une pièce dessinée et les couleurs de son coloris. */
    public record Layer(ClothingCatalog.Piece piece, List<String> colors) {
    }

    /** Les volumes d'une pièce, resserrés sur ce qui est porté dessous, et le côté de son atlas. */
    public record Volume(ClothingCatalog.Piece piece, List<String> colors, int atlas,
                         Map<Bone, List<Cuboids.Quad>> quads) {
    }

    private static final int REMEMBERED = 128;
    private static final Map<List<Worn>, Look> CACHE = Collections.synchronizedMap(
            new LinkedHashMap<>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<List<Worn>, Look> eldest) {
                    return size() > REMEMBERED;
                }
            });

    public static Look of(List<Worn> worn) {
        Look look = CACHE.get(worn);
        if (look == null) {
            look = build(List.copyOf(worn));
            CACHE.put(look.worn(), look);
        }
        return look;
    }

    private static Look build(List<Worn> worn) {
        ClothingCatalog catalog = ClothingCatalog.get();
        Map<ClothingSlot, ClothingCatalog.Piece> pieces = new EnumMap<>(ClothingSlot.class);
        Map<ClothingSlot, Integer> variants = new EnumMap<>(ClothingSlot.class);
        // Une pièce inconnue de ce client est ignorée plutôt que de laisser un trou.
        worn.forEach(entry -> catalog.piece(entry.piece()).ifPresent(piece -> {
            pieces.put(piece.slot(), piece);
            variants.put(piece.slot(), piece.clampVariant(entry.variant()));
        }));
        List<ClothingCatalog.Piece> drawn = WearRules.drawn(pieces);
        List<Layer> layers = new ArrayList<>();
        boolean noUnderwear = false, waist = false, hidden = false;
        double[] cut = null;
        for (ClothingCatalog.Piece piece : drawn) {
            layers.add(new Layer(piece, piece.variants().get(variants.get(piece.slot())).colors()));
            noUnderwear |= piece.hidesUnderwear();
            waist |= piece.slot() == ClothingSlot.BOTTOMS || piece.occupies().contains(ClothingSlot.BOTTOMS);
            switch (piece.hair().mode()) {
                case HIDE -> hidden = true;
                case CUT -> cut = new double[]{piece.hair().y(), piece.hair().k()};
                default -> {
                }
            }
        }
        return new Look(worn, List.copyOf(layers), noUnderwear, waist, hidden, hidden ? null : cut,
                SkirtLaw.of(drawn).orElse(null), volumes(layers));
    }

    private static List<Volume> volumes(List<Layer> layers) {
        List<Layer> solid = new ArrayList<>();
        List<Geometry> geometries = new ArrayList<>();
        for (Layer layer : layers) {
            Geometry geometry = Geometry.load(layer.piece().id());
            if (!geometry.cuboids().isEmpty()) {
                solid.add(layer);
                geometries.add(geometry);
            }
        }
        List<Geometry> fitted = Tighten.apply(geometries);
        List<Volume> volumes = new ArrayList<>(solid.size());
        for (int i = 0; i < solid.size(); i++) {
            Layer layer = solid.get(i);
            volumes.add(new Volume(layer.piece(), layer.colors(), fitted.get(i).atlas(), fitted.get(i).quads()));
        }
        return List.copyOf(volumes);
    }
}
