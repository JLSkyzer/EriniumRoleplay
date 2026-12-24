"""Produit les ressources d'apparence du mod à partir d'un pack (cheveux en cuboïdes et calques de peau).

    python tools/Convertir-Apparence.py <dossier du pack> [--catalogue <fichier>]

Le pack contient `catalogue.json` (contrat `erinium.apparence.v1`), `RP_Skin_Pack/manifest.json` et les dossiers de
coiffures. Sorties : `src/main/resources/assets/erinium_roleplay/appearance/` (recréé) et les clés
`character.option.*` des deux fichiers de langue. Les originaux ne sont que lus.
"""
import argparse
import json
import shutil
import sys
from pathlib import Path

import numpy as np
from PIL import Image
from scipy import ndimage

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src/main/resources/assets/erinium_roleplay"
OUT = ASSETS / "appearance"
TINTS = {"peau": "skin", "peau_chaude": "warm", "peau_froide": "cold", "levres": "lips", "cheveux": "hair",
         "iris": "iris", "tissu": "cloth", "fixed": "fixed"}
# Les couleurs naturelles des cheveux sont en tête (le tirage au hasard s'en tient à elles).
PALETTES = {
    "skin": ["#F0AE84", "#F6C19C", "#DB9A69", "#C27F52", "#A0623C", "#7A482B", "#54301F"],
    "hair": ["#3E281E", "#211A1B", "#65402A", "#85593A", "#B08040", "#D3A655", "#E3CC9E", "#A9441A", "#8C8D93",
             "#6B1525", "#274A86", "#CF5686"],
    "iris": ["#5A3B22", "#2E2019", "#4E7A8C", "#3F6FA8", "#5B7F4A", "#7C6A3C", "#6F7C85"],
    "cloth": ["#39424F", "#3B2D3D", "#1F1F24", "#C9C9C6", "#7A2E2E", "#3F5145"],
}
CATEGORIES = ["body", "underwear", "details", "eyes", "nose", "mouth", "brows"]


def png(image, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path, optimize=True)


def rgba(path):
    return np.array(Image.open(path).convert("RGBA"))


def mask(path):
    return np.array(Image.open(path).convert("L")) if path.exists() else np.zeros((512, 512), np.uint8)


def zones(folder, base):
    """Rouge : zone ; vert : seuil de grisonnement ; bleu : mèche. Les gouttières prennent la zone voisine."""
    textures = folder / "textures"
    zone = np.zeros(base.shape[:2], np.uint8)
    covered = np.zeros(base.shape[:2], bool)
    for index, name in enumerate(("primary", "secondary", "tertiary", "roots", "tips")):
        m = mask(textures / f"{name}_mask.png") > 0
        zone[m] = index
        covered |= m
    layers = np.dstack([zone, mask(textures / "gray_mask.png"),
                        np.where(mask(textures / "secondary_strands_mask.png") > 0, 255, 0).astype(np.uint8)])
    gutter = (base[..., 3] > 0) & ~covered
    if gutter.any() and covered.any():
        _, (ys, xs) = ndimage.distance_transform_edt(~covered, return_indices=True)
        layers[gutter] = layers[ys[gutter], xs[gutter]]
    return Image.fromarray(layers, "RGB")


def hair_entry(pack, item):
    folder = pack / item["dir"]
    geometry = json.loads((folder / "geometry.json").read_text(encoding="utf-8"))
    cuboids = [{k: c[k] for k in ("from", "to", "rotation", "pivot", "uv")} for c in geometry["cuboids"]]
    target = OUT / "hair" / item["id"]
    target.mkdir(parents=True, exist_ok=True)
    (target / "geometry.json").write_text(json.dumps({"cuboids": cuboids}, separators=(",", ":")), encoding="utf-8")
    base = rgba(folder / "textures/base.png")
    png(Image.fromarray(base), target / "base.png")
    png(zones(folder, base), target / "zones.png")
    shadow = folder / "textures/skin_shadow.png"
    if shadow.exists():
        png(Image.open(shadow).convert("RGBA"), target / "skin_shadow.png")
    return {"id": item["id"], "slot": item["slot"], "sexes": item["sexes"]}


def write_lang(names):
    for code, column in (("fr_fr", 0), ("en_us", 1)):
        path = ASSETS / "lang" / f"{code}.json"
        text = path.read_text(encoding="utf-8")
        newline = "\r\n" if "\r\n" in text else "\n"
        lines = [line for line in text.rstrip().split(newline) if not line.lstrip().startswith('"character.option.')]
        assert lines[-1] == "}", f"{path} : fin inattendue"
        lines.pop()
        while lines and not lines[-1].strip():
            lines.pop()
        lines[-1] = lines[-1].rstrip(",") + ","
        added = [f"  {json.dumps(key)}: {json.dumps(value[column], ensure_ascii=False)}," for key, value in names.items()]
        added[-1] = added[-1].rstrip(",")
        result = newline.join(lines + added + ["}"]) + newline
        json.loads(result)
        path.write_bytes(result.encode("utf-8"))


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("pack", type=Path)
    parser.add_argument("--catalogue", type=Path)
    args = parser.parse_args()
    pack = args.pack.resolve()
    source = json.loads((args.catalogue or pack / "catalogue.json").read_text(encoding="utf-8"))
    skin = pack / "RP_Skin_Pack"
    manifest = {e["id"]: e for e in json.loads((skin / "manifest.json").read_text(encoding="utf-8"))["layers"]}

    shutil.rmtree(OUT, ignore_errors=True)
    names = {}
    catalog = {"format": 1, "order": CATEGORIES, "palettes": PALETTES}
    copied = {}

    def layer(layer_id):
        entry = manifest[layer_id]
        name = "body/" + layer_id.lower()
        if name not in copied:
            png(Image.open(skin / entry["path"]).convert("RGBA"), OUT / f"{name}.png")
            copied[name] = TINTS[entry["tint"]]
        return {"file": name, "tint": copied[name]}

    for category in CATEGORIES:
        catalog[category] = []
        for option in source.get(category, []):
            layers = {sex: [layer(i) for i in ids] for sex, ids in option["layers"].items()}
            catalog[category].append({"id": option["id"], "layers": layers})
            names[f"character.option.{category}.{option['id']}"] = (option["name_fr"], option["name_en"])
    catalog["hair"] = []
    for item in source["hair"]:
        catalog["hair"].append(hair_entry(pack, item))
        names[f"character.option.hair.{item['id'].replace('/', '.')}"] = (item["name_fr"], item["name_en"])

    (OUT / "catalog.json").write_text(json.dumps(catalog, indent=1, ensure_ascii=False), encoding="utf-8")
    write_lang(names)
    total = sum(f.stat().st_size for f in OUT.rglob("*") if f.is_file())
    print(f"{len(catalog['hair'])} pièces, {len(copied)} calques, {total / 1e6:.1f} Mo dans {OUT}")


if __name__ == "__main__":
    sys.exit(main())
