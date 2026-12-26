"""Produit les ressources de vêtements du mod à partir d'un pack (`sourceapparence/vetements-v1`).

    python tools/Convertir-Vetements.py <dossier du pack> [--etape donnees|icones|vides|tout] [--procs N]

Le pack contient `PACK_02_VETEMENTS/` (les pièces fabriquées), `outils/` (moteur de rendu, teinte, registre des pièces et
des tenues) et `rendus/numeros_tenues.json` (les numéros T1, T2... des planches). Les originaux ne sont que lus.

Étapes :
    donnees  recrée `assets/erinium_roleplay/clothing/` (catalog.json, pieces/), les fichiers de langue de
             `assets/erinium_roleplay_clothing/lang/` et `src/test/resources/clothing/vecteurs.json`
             (les icônes partent avec le dossier : les refaire ensuite) ;
    icones   une icône 64 x 64 par coloris dans `clothing/icons/<emplacement>/<nom>/<variante>.png` ;
    vides    les silhouettes des cases vides dans `clothing/icons/empty/`.
Sans `--etape`, les trois dans cet ordre. Les icônes sont longues à rendre : `--tranche i/n` n'en fait qu'une part
(lancements courts sur une machine partagée). Pour regarder des essais sans toucher au dépôt : `--etape icones
--sortie <dossier> --pieces morceau,morceau --variantes 1`.
"""
import argparse
import json
import re
import shutil
import sys
import time
import unicodedata
from collections import Counter
from multiprocessing import Pool
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw
from scipy import ndimage

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src/main/resources/assets/erinium_roleplay/clothing"
LANG = ROOT / "src/main/resources/assets/erinium_roleplay_clothing/lang"
VECTORS = ROOT / "src/test/resources/clothing/vecteurs.json"

ICON = 64
# La pièce tient dans ce carré, le reste est la marge du contour.
ICON_FIT = 61
RENDER = 248
OUTLINE = (22, 24, 30)

# Bottes épaisses et pantalons évasés ou larges (NOTES.md, paragraphe 6) : le haut de la botte perce le tissu.
FLARED = ("pantalon/jean_patte", "pantalon/disco")
WIDE = ("pantalon/jean_baggy", "pantalon/lin_ete", "pantalon/pinces_large")
BOOTS = ("chaussures/bottes_neige", "chaussures/bottes_pluie", "chaussures/cavalieres", "chaussures/cowboy",
         "chaussures/cuissardes")
CONFLICTS = [(b, p) for b in BOOTS for p in FLARED] + [("chaussures/bottes_neige", p) for p in WIDE]

#          rotation du personnage (0 = de face), caméra au-dessus
VIEWS = {"chapeau": (-35, 16), "accessoire_cheveux": (-35, 14), "lunettes": (-24, 8), "oreilles": (-24, 6),
         "masque": (-28, 6), "collier": (-14, 8), "echarpe": (-18, 6), "haut": (-18, 6), "sous_haut": (-18, 6),
         "gilet": (-18, 6), "veste": (-18, 6), "insigne": (-12, 4), "sac": (145, 10), "gants": (0, 16),
         "poignet_gauche": (74, 28), "poignet_droit": (-74, 28), "bague": (72, 12), "ceinture": (-18, 28),
         "hanche": (38, 8), "pantalon": (-14, 6), "chaussettes": (-16, 8), "chaussures": (-36, 26)}
# Pièces portées à l'opposé des autres de leur emplacement, ou que la vue ordinaire montre mal.
PIECE_VIEWS = {"hanche/bandana_poche": (142, 8), "hanche/pochette_cuir": (142, 8), "sac/banane_poitrine": (-30, 8),
               "sac/matelasse_chaine": (-30, 8), "masque/piercings_visage": (-16, 4), "oreilles/piercings": (-70, 4),
               "chaussettes/socquettes": (-30, 36)}

# Trop fines pour se lire seules (anneaux plats, points de métal) : montrées portées, de près. Toutes les bagues, et :
CLOSE_UPS = ("masque/piercings_visage", "oreilles/piercings")
# Écart mis entre les deux jambes, sinon elles se touchent et la paire se lit comme un seul bloc.
LEG_GAP = {"pantalon": .9, "chaussettes": 1.2, "chaussures": 1.0}
# Coques et empiècements des gants sont sur le dos de la main, à l'extérieur du bras.
GLOVE_TURN = 62

# Les silhouettes des cases vides, dessinées sur une grille de 32 : P polygone, E ellipse (boîte), L trait (points,
# épaisseur). En minuscule, la même forme évide. Des formes simples se reconnaissent mieux qu'un rendu aplati.
EMPTY = {
    "sous_haut": [("P", (10, 3, 13, 3, 13, 7, 14.5, 9.5, 17.5, 9.5, 19, 7, 19, 3, 22, 3, 22.5, 12, 23, 29, 9, 29, 9.5, 12))],
    "haut": [("P", (11, 4, 13.5, 6, 18.5, 6, 21, 4, 30, 8.5, 27, 15.5, 23, 13.5, 23, 28, 9, 28, 9, 13.5, 5, 15.5, 2, 8.5))],
    "gilet": [("P", (9, 3, 13, 3, 16, 15, 19, 3, 23, 3, 24, 12, 24, 27, 19, 29, 16, 26, 13, 29, 8, 27, 8, 12)),
              ("e", (15, 17, 17, 19)), ("e", (15, 21, 17, 23))],
    "veste": [("P", (11, 2, 21, 2, 27, 5, 31, 25, 25.5, 27, 23.5, 15, 24, 30, 8, 30, 8.5, 15, 6.5, 27, 1, 25, 5, 5)),
              ("p", (13, 2, 19, 2, 16, 12)), ("l", (16, 12, 16, 30), 1.2), ("l", (9.5, 23, 13, 23), 1.2),
              ("l", (19, 23, 22.5, 23), 1.2)],
    "pantalon": [("P", (9, 3, 23, 3, 25.5, 29, 18.5, 29, 16, 13, 13.5, 29, 6.5, 29)), ("l", (9, 6.5, 23, 6.5), 1.2)],
    "chaussettes": [("P", (9, 3, 19, 3, 19, 17, 26, 21, 28.5, 24.5, 26.5, 28.5, 22, 29.5, 12, 25, 9, 20)),
                    ("l", (9, 7, 19, 7), 1.2), ("l", (9, 10, 19, 10), 1.2)],
    "chaussures": [("P", (3, 10, 10, 10, 13, 15, 18, 14, 21, 18, 28, 20, 30.5, 23, 30.5, 26, 3, 26)),
                   ("l", (3, 22.5, 31, 22.5), 1.2), ("l", (14.5, 16.5, 12.5, 19), 1), ("l", (18, 17, 16, 20), 1)],
    "ceinture": [("P", (1, 13, 31, 13, 31, 19, 1, 19)), ("P", (8, 9, 19, 9, 19, 23, 8, 23)),
                 ("p", (11, 12, 16, 12, 16, 20, 11, 20)), ("L", (11, 16, 19, 16), 1.6), ("e", (23, 15, 25, 17)),
                 ("e", (27, 15, 29, 17))],
    "gants": [("P", (10, 30, 10, 23, 4.5, 16.5, 6, 13.5, 8.5, 13.5, 11, 17, 11, 6, 12.5, 4.5, 14, 6, 14.5, 3, 16, 1.5,
                     18, 3, 18.5, 5, 20, 3.5, 22, 5, 22.5, 9, 24, 7.5, 26, 9, 25, 22, 23, 30)),
              ("l", (14.3, 5, 14.3, 15), 1), ("l", (18.3, 5, 18.3, 15), 1), ("l", (22.3, 8, 22.3, 15), 1),
              ("l", (10, 25, 24, 25), 1.2)],
    "chapeau": [("P", (8.5, 21, 10.5, 7, 13, 5.5, 16, 7.5, 19, 5.5, 21.5, 7, 23.5, 21)), ("E", (2, 17.5, 30, 26)),
                ("l", (9, 17.5, 23, 17.5), 2)],
    "accessoire_cheveux": [("P", (16, 12, 4, 5, 2, 7, 2, 19, 4, 21, 16, 15)),
                           ("P", (16, 12, 28, 5, 30, 7, 30, 19, 28, 21, 16, 15)),
                           ("P", (14, 16, 8, 29, 11.5, 27.5, 13.5, 30, 16, 18, 18.5, 30, 20.5, 27.5, 24, 29, 18, 16)),
                           ("E", (12.5, 9.5, 19.5, 17.5)), ("l", (6, 10, 11, 12.5), 1), ("l", (26, 10, 21, 12.5), 1)],
    "lunettes": [("E", (2, 11, 15, 23)), ("E", (17, 11, 30, 23)), ("e", (4.5, 13.5, 12.5, 20.5)),
                 ("e", (19.5, 13.5, 27.5, 20.5)), ("L", (13.5, 15, 16, 13.5, 18.5, 15), 2),
                 ("L", (2.5, 15, 1, 10), 1.8), ("L", (29.5, 15, 31, 10), 1.8)],
    "oreilles": [("E", (5, 3, 11, 9)), ("e", (7, 5, 9, 7)), ("L", (8, 9, 8, 14), 1.6),
                 ("P", (8, 12, 13, 22, 12, 27, 8, 29, 4, 27, 3, 22)),
                 ("E", (21, 3, 27, 9)), ("e", (23, 5, 25, 7)), ("L", (24, 9, 24, 14), 1.6),
                 ("P", (24, 12, 29, 22, 28, 27, 24, 29, 20, 27, 19, 22))],
    "masque": [("P", (8, 10, 16, 8, 24, 10, 25, 21, 16, 26, 7, 21)), ("L", (8, 11, 2, 12, 2.5, 18, 8, 21), 1.6),
               ("L", (24, 11, 30, 12, 29.5, 18, 24, 21), 1.6), ("l", (10, 14, 22, 14), 1.2),
               ("l", (10, 18, 22, 18), 1.2)],
    "collier": [("L", (6, 3, 6.5, 10, 9, 16, 12.5, 19.5, 16, 21, 19.5, 19.5, 23, 16, 25.5, 10, 26, 3), 2.4),
                ("P", (16, 19.5, 20.5, 24.5, 16, 30, 11.5, 24.5)), ("e", (14.8, 23.3, 17.2, 25.7))],
    "echarpe": [("P", (8, 3, 24, 3, 27, 7, 24, 11, 8, 11, 5, 7)), ("P", (8, 9, 15, 9, 14, 27, 6, 27)),
                ("P", (17, 9, 23, 9, 26, 24, 19, 25)), ("l", (6, 24, 15, 24), 1.2), ("l", (18, 21.5, 26, 21), 1.2),
                ("L", (7, 27, 6.6, 30), 1.2), ("L", (10, 27, 9.8, 30), 1.2), ("L", (13, 27, 12.8, 30), 1.2),
                ("L", (20, 25, 20.5, 28), 1.2), ("L", (23, 25, 23.8, 28), 1.2), ("l", (9, 9.5, 23, 9.5), 1)],
    "insigne": [("E", (5, 5, 27, 27)),
                ("p", (16, 8.5, 18.2, 13.4, 23.5, 14, 19.5, 17.5, 20.7, 22.8, 16, 20, 11.3, 22.8, 12.5, 17.5, 8.5, 14,
                       13.8, 13.4))],
    "sac": [("L", (12, 7, 12.5, 3, 19.5, 3, 20, 7), 2), ("P", (8, 9, 11, 6, 21, 6, 24, 9, 26, 29, 6, 29)),
            ("P", (3, 16, 6, 14, 6, 27, 3, 26)), ("P", (29, 16, 26, 14, 26, 27, 29, 26)),
            ("l", (9, 17, 23, 17), 1.2), ("l", (10, 20, 22, 20, 22, 26, 10, 26, 10, 20), 1.2)],
    "poignet_gauche": [("P", (12, 1, 20, 1, 21, 10, 11, 10)), ("P", (11, 22, 21, 22, 20, 31, 12, 31)),
                       ("E", (6, 6, 26, 26)), ("e", (9, 9, 23, 23)), ("L", (16, 11, 16, 16, 20, 18.5), 1.8),
                       ("P", (26, 14.5, 28, 14.5, 28, 17.5, 26, 17.5))],
    "poignet_droit": [("E", (3 + x, 8 + y, 8 + x, 13 + y)) for x, y in
                      ((0, 5.5), (2, 1.5), (6, -.8), (10.5, -1.5), (15, -.8), (19, 1.5), (21, 5.5), (19, 9.5),
                       (15, 11.8), (10.5, 12.5), (6, 11.8), (2, 9.5))],
    "bague": [("E", (6, 10, 26, 30)), ("e", (10, 14, 22, 26)), ("P", (11, 6, 13.5, 2.5, 18.5, 2.5, 21, 6, 16, 12.5)),
              ("l", (11, 6, 21, 6), .8)],
    "hanche": [("L", (1, 11, 8, 14), 2.6), ("L", (31, 11, 24, 14), 2.6),
               ("P", (6, 13, 10, 11, 22, 11, 26, 13, 26, 22, 22, 25, 10, 25, 6, 22)), ("l", (8, 15.5, 24, 15.5), 1.2),
               ("L", (19, 15.5, 19, 18.5), 1.2), ("l", (10, 20.5, 22, 20.5), 1)],
}

_PACK = None


def use_pack(pack):
    """Rend importables les outils du pack, sans rien y écrire."""
    global _PACK
    _PACK = Path(pack)
    sys.dont_write_bytecode = True
    tools = str(_PACK / "outils")
    if tools not in sys.path:
        sys.path.insert(0, tools)


def read_json(path):
    return json.loads(Path(path).read_text(encoding="utf-8"))


def write_json(path, value, **options):
    path.parent.mkdir(parents=True, exist_ok=True)
    text = json.dumps(value, ensure_ascii=False, **options) + "\n"
    path.write_text(text, encoding="utf-8", newline="\n")


def slug(text):
    plain = unicodedata.normalize("NFKD", text).encode("ascii", "ignore").decode().lower()
    return re.sub(r"[^a-z0-9]+", "_", plain).strip("_")


# ---------- données ----------

def source_pieces():
    from registre import EMPLACEMENTS, PACK
    pieces = [read_json(f) for f in sorted(PACK.glob("*/*/piece.json"))]
    order = list(EMPLACEMENTS)
    return sorted(pieces, key=lambda m: (order.index(m["emplacement"]), m["id"]))


def variant_keys(pieces):
    """Une clé par couple (nom anglais, nom français) : « Black » s'accorde (Noir, Noire, Noires)."""
    uses = Counter((slug(v["name_en"]), v["name_fr"], v["name_en"]) for m in pieces for v in m["variantes"])
    by_en = {}
    for (en, fr, english), count in uses.items():
        by_en.setdefault(en, Counter())[fr] += count
    keys, texts = {}, {}
    for en, french in sorted(by_en.items()):
        ordered = sorted(french, key=lambda fr: (-french[fr], fr))
        for index, fr in enumerate(ordered):
            key = f"clothing.erinium_roleplay.variant.{en}" + (f"_{slug(fr)}" if index else "")
            assert key not in texts, f"clé de variante en double : {key}"
            keys[en, fr] = key
            english = min(e for (s, f, e) in uses if s == en and f == fr)
            texts[key] = (fr, english)
    return keys, texts


def hair_rule(value):
    if isinstance(value, list):
        assert value[0] == "couper"
        return {"cut": value[1:]}
    return {"garder": "keep", "cacher": "hide"}[value]


def skirt_of(geometry):
    """Ce que `rendu.loi_jupe` tire d'une pièce : le bas du pan avant le plus long et son évasement. None sans jupe."""
    panels = [(c["pivot"][1] - (c["to"][1] - c["from"][1]) * np.cos(np.radians(c["rotation"][0])), c["rotation"][0])
              for c in geometry["cuboids"]
              if c["bone"] == "skirt_front" and "north" in c["uv"] and c["from"][2] == c["to"][2]]
    if not panels:
        return None
    bottom, flare = min(panels)
    return {"bottom": float(bottom), "flare": float(flare)}


def lab(color):
    rgb = np.array([int(color[i:i + 2], 16) for i in (1, 3, 5)]) / 255
    rgb = np.where(rgb > .04045, ((rgb + .055) / 1.055) ** 2.4, rgb / 12.92)
    xyz = np.array([[.4124, .3576, .1805], [.2126, .7152, .0722], [.0193, .1192, .9505]]) @ rgb
    xyz /= (.95047, 1.0, 1.08883)
    f = np.where(xyz > .008856, np.cbrt(xyz), 7.787 * xyz + 16 / 116)
    return np.array([116 * f[1] - 16, 500 * (f[0] - f[1]), 200 * (f[1] - f[2])])


def distance(a, b):
    """Écart de couleurs entre deux coloris, la première zone comptant le plus."""
    return float(sum(w * np.linalg.norm(lab(x) - lab(y)) for w, x, y in zip((1.0, .5, .35), a, b)))


def variant_index(piece, wanted, notes, outfit):
    """`wanted` : None (origine), nom français d'une variante, ou couleurs (complétées par celles d'origine)."""
    if wanted is None:
        return 0
    if isinstance(wanted, str):
        for index, variant in enumerate(piece["variantes"]):
            if variant["name_fr"] == wanted:
                return index
        notes.append(f"{outfit} : {piece['id']} n'a pas de variante « {wanted} », origine prise")
        return 0
    base = [z["defaut"] for z in piece["zones"]]
    colors = [c or b for c, b in zip(list(wanted) + [None] * 3, base)]
    for index, variant in enumerate(piece["variantes"]):
        if [c.upper() for c in variant["couleurs"]] == [c.upper() for c in colors]:
            return index
    best = min(range(len(piece["variantes"])), key=lambda i: distance(colors, piece["variantes"][i]["couleurs"]))
    variant = piece["variantes"][best]
    notes.append(f"{outfit} : {piece['id']} {colors} hors variantes, pris « {variant['name_fr']} » "
                 f"{variant['couleurs']} (écart {distance(colors, variant['couleurs']):.0f})")
    return best


def refusals(entries, sexes):
    """Ce que les règles du mod refuseraient dans une tenue (vérification, rien n'est corrigé)."""
    out, taken = [], {}
    for entry in entries:
        for slot in [entry["slot"], *entry["occupies"]]:
            if slot in taken:
                out.append(f"{entry['id']} et {taken[slot]} prennent l'emplacement {slot}")
            taken[slot] = entry["id"]
        missing = [s for s in sexes if s not in entry["sexes"]]
        if missing:
            out.append(f"{entry['id']} n'est pas pour le sexe {''.join(missing)}")
    for entry in entries:
        for slot in entry["incompatible"]:
            if slot in taken and taken[slot] != entry["id"]:
                out.append(f"{entry['id']} refuse l'emplacement {slot} pris par {taken[slot]}")
        for other in entry["conflicts"]:
            if other in taken.values() and entry["id"] < other:
                out.append(f"{entry['id']} et {other} sont en conflit")
    return out


def outfits(pieces, entries, pack):
    from registre import TENUES, decouvrir, ERREURS
    decouvrir()
    assert not ERREURS, f"modules de pièces cassés : {list(ERREURS)}"
    numbers = read_json(pack / "rendus/numeros_tenues.json")
    assert set(TENUES) <= set(numbers), f"tenues sans numéro : {set(TENUES) - set(numbers)}"
    known = {m["id"]: m for m in pieces}
    out, notes, names = [], [], {}
    for outfit in sorted(TENUES.values(), key=lambda t: numbers[t["id"]]):
        ident = f"T{numbers[outfit['id']]}"
        chosen = []
        for piece, wanted in outfit["pieces"].items():
            if piece not in known:
                notes.append(f"{ident} : pièce absente {piece}")
                continue
            chosen.append({"piece": piece, "variant": variant_index(known[piece], wanted, notes, ident)})
        for problem in refusals([entries[c["piece"]] for c in chosen], outfit["sexes"]):
            notes.append(f"{ident} : {problem}")
        out.append({"id": ident, "sexes": outfit["sexes"], "pieces": chosen})
        names[f"clothing.erinium_roleplay.outfit.{ident}"] = (outfit["name_fr"], outfit["name_en"])
    return out, notes, names


def data_step(pack):
    from registre import EMPLACEMENTS, PACK
    pieces = source_pieces()
    keys, names = variant_keys(pieces)
    shutil.rmtree(ASSETS, ignore_errors=True)
    entries = {}
    for m in pieces:
        ident = m["id"]
        source, target = PACK / ident, ASSETS / "pieces" / ident
        files = ["geometry.json", *sorted(m["fichiers"].values())]
        target.mkdir(parents=True, exist_ok=True)
        for name in files:
            shutil.copyfile(source / name, target / name)
        entry = {"id": ident, "slot": m["emplacement"], "occupies": m["occupe"], "sexes": m["sexes"],
                 "materials": [z["matiere"] for z in m["zones"]],
                 "variants": [{"key": keys[slug(v["name_en"]), v["name_fr"]], "colors": v["couleurs"]}
                              for v in m["variantes"]],
                 "hair": hair_rule(m["cheveux"]), "hides": m["masque"], "incompatible": m["incompatible"],
                 "conflicts": sorted({b for a, b in CONFLICTS if a == ident} | {a for a, b in CONFLICTS if b == ident}),
                 "over": m["par_dessus"], "hidesUnderwear": m["sous_vetements"] == "cacher", "files": files}
        skirt = skirt_of(read_json(source / "geometry.json"))
        if skirt:
            entry["skirt"] = skirt
        entries[ident] = entry
        names["clothing.erinium_roleplay.piece." + ident.replace("/", ".")] = (m["name_fr"], m["name_en"])
    missing = {p for pair in CONFLICTS for p in pair} - set(entries)
    assert not missing, f"pièces en conflit introuvables : {missing}"
    outfit_list, notes, outfit_names = outfits(pieces, entries, pack)
    names.update(outfit_names)
    for slot, (fr, en, _) in EMPLACEMENTS.items():
        names[f"clothing.erinium_roleplay.slot.{slot}"] = (fr, en)
    write_catalog([{"id": k, "rank": r} for k, (_, _, r) in EMPLACEMENTS.items()], list(entries.values()), outfit_list)
    for code, column in (("fr_fr", 0), ("en_us", 1)):
        write_json(LANG / f"{code}.json", {k: names[k][column] for k in sorted(names)}, indent=2)
    vectors(pieces)
    print(f"{len(entries)} pièces, {sum(len(e['variants']) for e in entries.values())} coloris, "
          f"{len(outfit_list)} tenues, {len(names)} clés de langue")
    for note in notes:
        print("  !", note)


def write_catalog(slots, pieces, outfit_list):
    """Une ligne par emplacement, pièce ou tenue : lisible et comparable sans être énorme."""
    def lines(items):
        return ",\n".join("  " + json.dumps(i, ensure_ascii=False, separators=(",", ":")) for i in items)
    text = (f'{{"version":1,\n"slots":[\n{lines(slots)}\n],\n"pieces":[\n{lines(pieces)}\n],\n'
            f'"outfits":[\n{lines(outfit_list)}\n]}}\n')
    json.loads(text)
    ASSETS.mkdir(parents=True, exist_ok=True)
    (ASSETS / "catalog.json").write_text(text, encoding="utf-8", newline="\n")


# ---------- vecteurs d'essai ----------

def hexa(color):
    return "#%02X%02X%02X" % tuple(int(v) for v in color)


def vectors(pieces):
    from teinte import MATIERES, rampe
    from scene import teinter
    fixed_colors = ["#000000", "#FFFFFF", "#C81E28", "#2A6FDB", "#8FBF2E", "#7F7F7F", "#2A3A55", "#E4DCCB"]
    ramps = []
    for material in MATIERES:
        used = [c for m in pieces for v in m["variantes"]
                for z, c in zip(m["zones"], v["couleurs"]) if z["matiere"] == material]
        for color in dict.fromkeys(fixed_colors + [c for c, _ in Counter(used).most_common(3)]):
            ramps.append({"color": color, "material": material, "table": "".join("%02X%02X%02X" % tuple(v) for v in rampe(color, material))})

    rng = np.random.default_rng(20261226)
    materials = list(dict.fromkeys(z["matiere"] for m in pieces for z in m["zones"]))

    def weights_case(kind):
        if kind == "plein":
            w = [0, 0, 0]
            w[rng.integers(3)] = 255
            return w
        if kind == "melange":
            a, b = sorted(rng.integers(0, 256, 2))
            return [int(a), int(b - a), int(255 - b)]
        if kind == "partiel":
            return [int(x) for x in rng.integers(0, 90, 3)]
        return [0, 0, 0]

    tints = []
    kinds = ["plein"] * 12 + ["melange"] * 24 + ["partiel"] * 8 + ["vide"] * 2 + ["sans_zones"] * 6 + ["fixe"] * 16
    for number, kind in enumerate(kinds):
        count = 1 + number % 3
        chosen = [materials[int(i)] for i in rng.integers(0, len(materials), count)]
        colors = [hexa(rng.integers(0, 256, 3)) for _ in range(count)]
        gray = int(rng.integers(0, 256))
        weights = None if kind == "sans_zones" else weights_case("melange" if kind == "fixe" else kind)
        overlay = None
        if kind == "fixe":
            overlay = [int(x) for x in rng.integers(0, 256, 3)] + [[0, 255, 128, int(rng.integers(1, 255))][number % 4]]
        images = {"volume_gris": np.array([[[gray, 255]]], np.uint8)}
        if weights is not None:
            images["volume_zones"] = np.array([[weights]], np.uint8)
        if overlay is not None:
            images["volume_fixe"] = np.array([[overlay]], np.uint8)
        meta = {"zones": [{"matiere": m} for m in chosen]}
        result = teinter(images, "volume", meta, colors)[0, 0, :3]
        tints.append({"gray": gray, "weights": weights, "colors": colors, "materials": chosen, "fixed": overlay,
                      "expected": [int(v) for v in result]})

    doc = {
        "format": 1,
        "description": [
            "Calculé par outils/teinte.py et outils/scene.py du pack (tools/Convertir-Vetements.py).",
            "materials : les dix nombres de chaque matière, dans l'ordre de teinte.MATIERES "
            "(pivot, gamma, sat_o, h_ombre, a_ombre, gain, ajout, desat, h_lum, a_lum).",
            "ramps : table = 256 couleurs RRGGBB collées, pour les gris 0 à 255 de teinte.rampe(color, material).",
            "tints : un texel. weights = poids R, V, B de l'image zones (null : pas d'image zones, tout est en zone 1) ; "
            "seules les len(colors) premières voies comptent ; somme = poids x rampe[gray] / max(somme des poids, 1). "
            "fixed = RVBA de l'image fixe posée par-dessus (null : aucune). expected = floor(valeur + 0,5) par canal.",
        ],
        "materials": {k: list(v) for k, v in MATIERES.items()},
        "ramps": ramps,
        "tints": tints,
    }
    lines = lambda items: ",\n".join("  " + json.dumps(i, ensure_ascii=False, separators=(",", ":")) for i in items)
    head = json.dumps({k: doc[k] for k in ("format", "description", "materials")}, ensure_ascii=False, indent=1)
    text = head[:-2] + f',\n "ramps": [\n{lines(ramps)}\n ],\n "tints": [\n{lines(tints)}\n ]\n}}\n'
    json.loads(text)
    VECTORS.parent.mkdir(parents=True, exist_ok=True)
    VECTORS.write_text(text, encoding="utf-8", newline="\n")


# ---------- icônes ----------

def bring_together(groups):
    """Deux moitiés sans rien au milieu (gants, boucles d'oreilles) sont rapprochées, sinon elles sont minuscules.
    groups : [(centre x du cuboïde, faces)...]."""
    spans = [(min(min(q[0][0], (q[0] + q[1])[0], (q[0] + q[2])[0]) for q in faces),
              max(max(q[0][0], (q[0] + q[1])[0], (q[0] + q[2])[0]) for q in faces)) for _, faces in groups]
    left = [s for (x, _), s in zip(groups, spans) if x < 0]
    right = [s for (x, _), s in zip(groups, spans) if x >= 0]
    shift = 0.0
    if left and right:
        inner, outer = max(b for _, b in left), min(a for a, _ in right)
        width = max(max(b for _, b in left) - min(a for a, _ in left), max(b for _, b in right) - min(a for a, _ in right))
        wanted = max(.8, .22 * width)
        if outer - inner > wanted:
            shift = (outer - inner - wanted) / 2
    out = []
    for x, faces in groups:
        move = np.array([shift if x < 0 else -shift, 0, 0])
        out += [(q[0] + move, *q[1:]) for q in faces]
    return out


def spread(meta, bone, faces):
    """Présente les deux membres d'une paire : jambes un peu écartées, gants tournés pour montrer leur dos."""
    if meta["emplacement"] == "gants" and bone in ("right_arm", "left_arm"):
        from rendu import euler
        side = -1 if bone == "right_arm" else 1
        turn, axis = euler(0, side * GLOVE_TURN, 0), np.array([side * 6.0, 0, 0])
        return [(turn @ (q[0] - axis) + axis, turn @ q[1], turn @ q[2], turn @ q[3], *q[4:]) for q in faces]
    half = LEG_GAP.get(meta["emplacement"], 1.0) / 2
    shift = {"right_leg": -half, "left_leg": half}.get(bone)
    return faces if shift is None else [(q[0] + np.array([shift, 0, 0]), *q[1:]) for q in faces]


def centre(faces):
    return float(np.mean([(q[0] + (q[1] + q[2]) / 2)[0] for q in faces]))


def worn_groups(meta, geometry, texture):
    """Les volumes d'une pièce seule, au repos : [(centre x, faces)...]."""
    from rendu import loi_jupe, pose, quads_volumes
    from scene import resserrer
    bones = pose(0, (0, 0), loi_jupe([(meta["emplacement"], geometry)]))
    tight = resserrer([geometry])[0]
    groups = []
    for cuboid in tight["cuboids"]:
        faces = spread(meta, cuboid["bone"], quads_volumes({"cuboids": [cuboid]}, texture, bones))
        groups.append((centre(faces), faces))
    return groups


def frame(quads, yaw, pitch, margin=1.04):
    """-> (point visé, champ en degrés) qui font entrer toutes les faces dans une image carrée."""
    from rendu import euler
    points = np.array([p for q in quads for p in (q[0], q[0] + q[1], q[0] + q[2])]
                      + [q[0] + q[1] + q[2] for q in quads if not q[-1]])
    center = (points.min(0) + points.max(0)) / 2
    turned = (points - center) @ euler(0, yaw, 0).T
    a, far = np.radians(pitch), 80.0
    depth = far + turned[:, 2] * np.cos(a) - turned[:, 1] * np.sin(a)
    x = turned[:, 0] / depth
    y = (turned[:, 1] * np.cos(a) + turned[:, 2] * np.sin(a)) / depth
    middle = np.array([(x.max() + x.min()) / 2, (y.max() + y.min()) / 2])
    half = max(x.max() - x.min(), y.max() - y.min()) / 2 * margin + np.abs(middle).max()
    return center, float(np.degrees(2 * np.arctan(half))), far


def render(quads, center, fov, far, yaw, pitch, flat=False):
    from rendu import rendre
    # `rendre` tourne autour de la verticale passant par (cible x, z) : on vise le centre de la pièce.
    return rendre(quads, RENDER, RENDER, tuple(center), far, fov, yaw, pitch, (0, 0, 0), flat)


def shrink(rgb, mask, box):
    """Recadre sur `box` et réduit à la taille de l'icône, couleurs prémultipliées pour des bords propres."""
    x0, y0, x1, y1 = box
    rgba = np.dstack([rgb, mask.astype(np.uint8) * 255])[y0:y1, x0:x1]
    w, h = x1 - x0, y1 - y0
    scale = ICON_FIT / max(w, h)
    size = (max(1, round(w * scale)), max(1, round(h * scale)))
    small = Image.fromarray(rgba, "RGBA").convert("RGBa").resize(size, Image.BOX).convert("RGBA")
    out = Image.new("RGBA", (ICON, ICON))
    out.paste(small, ((ICON - size[0]) // 2, (ICON - size[1]) // 2))
    return out


def outline(image):
    """Un liseré sombre détache la pièce du fond de la case et garde visibles les chaînes et les montures."""
    a = np.array(image).astype(np.float32)
    alpha = a[..., 3] / 255
    around = ndimage.grey_dilation(alpha, footprint=np.array([[0, 1, 0], [1, 1, 1], [0, 1, 0]])) * .72
    total = alpha + around * (1 - alpha)
    color = (a[..., :3] * alpha[..., None] + np.array(OUTLINE) * (around * (1 - alpha))[..., None]) / np.maximum(total, 1e-6)[..., None]
    return Image.fromarray(np.dstack([color + .5, total * 255 + .5]).clip(0, 255).astype(np.uint8), "RGBA")


def bounds(mask):
    y, x = np.nonzero(mask.any(1))[0], np.nonzero(mask.any(0))[0]
    assert len(y), "rendu vide"
    return int(x[0]), int(y[0]), int(x[-1]) + 1, int(y[-1]) + 1


def view_of(meta, geometry):
    yaw, pitch = PIECE_VIEWS.get(meta["id"], VIEWS[meta["emplacement"]])
    points = [c["from"] for c in geometry["cuboids"]] + [c["to"] for c in geometry["cuboids"]]
    if meta["emplacement"] in ("chapeau", "accessoire_cheveux") and points and min(p[2] for p in points) > 1.5:
        yaw = 145  # elle se porte derrière la tête
    if meta["emplacement"] == "bague" and points and np.mean([p[0] for p in points]) < 0:
        yaw = -yaw  # selon la main qui la porte
    return yaw, pitch


def volume_icon(meta, geometry, images, colors):
    from rendu import Atlas
    from scene import teinter
    texture = Atlas(teinter(images, "volume", meta, colors))
    quads = bring_together(worn_groups(meta, geometry, texture))
    yaw, pitch = view_of(meta, geometry)
    center, fov, far = frame(quads, yaw, pitch)
    rgb, mask = render(quads, center, fov, far, yaw, pitch)
    return outline(shrink(rgb, mask, bounds(mask)))


def close_icon(meta, geometry, images, colors):
    """Une pièce minuscule portée sur le mannequin, cadrée sur elle."""
    from rendu import Atlas, pose, quads_joueur
    from scene import mannequin, teinter
    person = "femme" if meta["sexes"] == ["f"] else "homme"
    if meta["id"] == "oreilles/piercings":  # une oreille suffit, de profil
        geometry = dict(geometry, cuboids=[c for c in geometry["cuboids"] if c["from"][0] < 0])
    groups = worn_groups(meta, geometry, Atlas(teinter(images, "volume", meta, colors)))
    piece = len(groups)
    skin = Atlas(mannequin(person), 0)
    for bone in dict.fromkeys(c["bone"] for c in geometry["cuboids"]):
        faces = quads_joueur(skin, pose(0), (bone,))
        groups.append((centre(faces), faces))
    # Le même déplacement pour la pièce et pour le membre : on rapproche d'abord tout, puis on sépare les faces.
    counts = [len(f) for _, f in groups]
    moved = bring_together(groups)
    alone = moved[:sum(counts[:piece])]
    yaw, pitch = view_of(meta, geometry)
    center, fov, far = frame(alone, yaw, pitch, 1.3)
    _, only = render(alone, center, fov, far, yaw, pitch)
    rgb, mask = render(moved, center, fov, far, yaw, pitch)
    x0, y0, x1, y1 = bounds(only)
    half = max(x1 - x0, y1 - y0) * .62
    cx, cy = (x0 + x1) / 2, (y0 + y1) / 2
    box = (max(0, int(cx - half)), max(0, int(cy - half)), min(RENDER, int(cx + half) + 1), min(RENDER, int(cy + half) + 1))
    return outline(shrink(rgb, mask, box))


def draw_icon(meta, geometry, images, colors):
    if not geometry["cuboids"]:
        return skin_icon(meta, geometry, images, colors)
    if meta["emplacement"] == "bague" or meta["id"] in CLOSE_UPS:
        return close_icon(meta, geometry, images, colors)
    return volume_icon(meta, geometry, images, colors)


def skin_icon(meta, geometry, images, colors):
    """Une pièce seulement peinte sur la peau se montre portée : les membres qu'elle couvre, cadrés sur elle."""
    from rendu import Atlas, PARTIES, pose, quads_joueur, uv_skin
    from scene import mannequin, poser, rogner, teinter
    person = "femme" if meta["sexes"] == ["f"] else "homme"
    skin = mannequin(person + ("_base" if meta["sous_vetements"] == "cacher" else "")).copy()
    painted = np.zeros(skin.shape[:2], bool)
    if "peau_ombre" in images:
        shadow = np.array(Image.fromarray(images["peau_ombre"]).resize((skin.shape[1], skin.shape[0]), Image.BILINEAR))
        poser(skin, rogner(np.dstack([np.zeros(skin.shape[:2] + (3,), np.uint8), shadow])))
    if "peau_gris" in images:
        layer = teinter(images, "peau", meta, colors)
        poser(skin, rogner(layer))
        painted = layer[..., 3] > 40
    parts = [name for name in PARTIES
             if sum(int(painted[v0:v1, u0:u1].sum()) for u0, v0, u1, v1 in uv_skin(name, skin.shape[0]).values()) > 400]
    assert parts, f"{meta['id']} : rien de peint"
    bones = pose(0)
    mark = skin.copy()
    mark[..., :3] = np.where(painted[..., None], 255, 0)
    mark[..., 3] = 255
    yaw, pitch = view_of(meta, geometry)
    def limbs(texture):
        return [q for part in parts for q in spread(meta, part, quads_joueur(texture, bones, (part,)))]

    quads = limbs(Atlas(skin, 0))
    center, fov, far = frame(quads, yaw, pitch)
    rgb, mask = render(quads, center, fov, far, yaw, pitch)
    seen, _ = render(limbs(Atlas(mark, 0, mips=0)), center, fov, far, yaw, pitch, True)
    x0, y0, x1, y1 = bounds(seen[..., 0] > 127)
    pad = max(x1 - x0, y1 - y0) // 20
    box = (max(0, x0 - pad), max(0, y0 - pad), min(RENDER, x1 + pad), min(RENDER, y1 + pad))
    return outline(shrink(rgb, mask, box))


def load_piece(ident):
    from registre import PACK
    folder = PACK / ident
    meta = read_json(folder / "piece.json")
    images = {k: np.array(Image.open(folder / f)) for k, f in meta["fichiers"].items()}
    return meta, read_json(folder / "geometry.json"), images


def icon_task(task):
    ident, indices, target = task
    meta, geometry, images = load_piece(ident)
    folder = Path(target) / ident
    folder.mkdir(parents=True, exist_ok=True)
    for index in indices:
        try:
            draw_icon(meta, geometry, images, meta["variantes"][index]["couleurs"]).save(folder / f"{index}.png", optimize=True)
        except Exception as error:
            raise RuntimeError(f"{ident} variante {index} : {error!r}") from error
    return ident, len(indices)


def icon_step(pack, args):
    pieces = source_pieces()
    target = args.sortie or ASSETS / "icons"
    if args.pieces:
        wanted = args.pieces.split(",")
        pieces = [m for m in pieces if any(w in m["id"] for w in wanted)]
    if args.tranche:
        part, count = map(int, args.tranche.split("/"))
        pieces = pieces[part - 1::count]
    tasks = [(m["id"], list(range(len(m["variantes"])))[:args.variantes], str(target)) for m in pieces]
    done, start = 0, time.monotonic()
    with Pool(args.procs, use_pack, (str(pack),)) as pool:
        for number, (ident, count) in enumerate(pool.imap_unordered(icon_task, tasks, 1), 1):
            done += count
            if number % 25 == 0 or number == len(tasks):
                print(f"{number}/{len(tasks)} pièces, {done} icônes, {time.monotonic() - start:.0f} s", flush=True)


def silhouette(shapes):
    """Dessine une silhouette en gris transparent, lissée."""
    big = 16
    mask = Image.new("L", (32 * big, 32 * big))
    d = ImageDraw.Draw(mask)
    for kind, points, *width in shapes:
        value = 255 if kind.isupper() else 0
        scaled = [v * big for v in points]
        if kind.upper() == "P":
            d.polygon(scaled, fill=value)
        elif kind.upper() == "E":
            d.ellipse(scaled, fill=value)
        else:
            w = round(width[0] * big)
            d.line(scaled, fill=value, width=w, joint="curve")
            for x, y in (scaled[:2], scaled[-2:]):
                d.ellipse((x - w / 2, y - w / 2, x + w / 2, y + w / 2), fill=value)
    alpha = np.array(mask.resize((ICON, ICON), Image.BOX)).astype(np.float32) * .42
    color = np.full((ICON, ICON, 3), 40, np.uint8)
    return Image.fromarray(np.dstack([color, (alpha + .5).astype(np.uint8)]), "RGBA")


def empty_step(args):
    from registre import EMPLACEMENTS
    target = (args.sortie or ASSETS / "icons") / "empty"
    target.mkdir(parents=True, exist_ok=True)
    assert set(EMPTY) == set(EMPLACEMENTS)
    for slot, shapes in EMPTY.items():
        silhouette(shapes).save(target / f"{slot}.png", optimize=True)
    print(f"{len(EMPTY)} cases vides")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("pack", type=Path)
    parser.add_argument("--etape", choices=("donnees", "icones", "vides", "tout"), default="tout")
    parser.add_argument("--procs", type=int, default=2)
    parser.add_argument("--tranche", help="i/n : la i-ème des n parts des icônes")
    parser.add_argument("--pieces", help="morceaux d'identifiants séparés par des virgules (essais)")
    parser.add_argument("--variantes", type=int, help="nombre de coloris par pièce (essais)")
    parser.add_argument("--sortie", type=Path, help="dossier d'essai des icônes")
    args = parser.parse_args()
    pack = args.pack.resolve()
    use_pack(pack)
    if args.etape in ("donnees", "tout"):
        data_step(pack)
    if args.etape in ("icones", "tout"):
        icon_step(pack, args)
    if args.etape in ("vides", "tout"):
        empty_step(args)
    total = sum(f.stat().st_size for folder in (ASSETS, LANG, VECTORS.parent) if folder.exists()
                for f in folder.rglob("*") if f.is_file())
    print(f"ressources de vêtements : {total / 1e6:.1f} Mo")


if __name__ == "__main__":
    sys.exit(main())
