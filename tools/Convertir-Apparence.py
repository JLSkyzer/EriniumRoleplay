"""Produit les ressources d'apparence du mod à partir d'un pack (cheveux en cuboïdes et calques de peau).

    python tools/Convertir-Apparence.py <dossier du pack> [--catalogue <fichier>]

Le pack contient `catalogue.json` (contrat `erinium.apparence.v1`), `RP_Skin_Pack/manifest.json` et les dossiers de
coiffures, et `outils/` (`rendu.py`, `teinte.py`). Sorties : `src/main/resources/assets/erinium_roleplay/appearance/` et
`.../html/character/thumb/` (les vignettes de la page), tous deux recréés, et les clés `character.option.*` des deux
fichiers de langue. Les originaux ne sont que lus.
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
THUMBS = ASSETS / "html/character/thumb"
THUMB = 128
# Côtés du skin et de l'atlas d'une coiffure (SkinComposer.SIZE et HAIR_SIZE).
SKIN = 2048
HAIR = 2048
HAIR_COLOR = "#5A3A26"
SKIN_COLOR = "#DB9A69"
IRIS_COLOR = "#4E7A8C"
CLOTH_COLOR = "#39424F"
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


def skin_sized(path):
    """Un calque de peau à la taille du skin ; une ombre de coiffure plus petite est agrandie en douceur."""
    image = Image.open(path).convert("RGBA")
    return image if image.width == SKIN else image.resize((SKIN, SKIN), Image.BICUBIC)


def rgba(path):
    return np.array(Image.open(path).convert("RGBA"))


def mask(path, shape):
    return np.array(Image.open(path).convert("L")) if path.exists() else np.zeros(shape, np.uint8)


def zones(folder, base):
    """Rouge : zone ; vert : seuil de grisonnement ; bleu : mèche. Les gouttières prennent la zone voisine."""
    textures = folder / "textures"
    zone = np.zeros(base.shape[:2], np.uint8)
    covered = np.zeros(base.shape[:2], bool)
    for index, name in enumerate(("primary", "secondary", "tertiary", "roots", "tips")):
        m = mask(textures / f"{name}_mask.png", zone.shape) > 0
        zone[m] = index
        covered |= m
    layers = np.dstack([zone, mask(textures / "gray_mask.png", zone.shape),
                        np.where(mask(textures / "secondary_strands_mask.png", zone.shape) > 0, 255, 0).astype(np.uint8)])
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
    assert geometry["atlas"] == [HAIR, HAIR] and base.shape[:2] == (HAIR, HAIR), f"{item['id']} : atlas {HAIR} attendu"
    assert (base[..., 0] == base[..., 1]).all() and (base[..., 0] == base[..., 2]).all(), f"{item['id']} : gris attendu"
    # Gris et alpha suffisent : deux fois moins lourd que RGBA, et le mod relit les quatre canaux.
    png(Image.fromarray(base).convert("LA"), target / "base.png")
    png(zones(folder, base), target / "zones.png")
    shadow = folder / "textures/skin_shadow.png"
    if shadow.exists():
        png(skin_sized(shadow), target / "skin_shadow.png")
    return {"id": item["id"], "slot": item["slot"], "sexes": item["sexes"]}


def thumbnails(pack, source, manifest, out):
    sys.path.insert(0, str(pack / "outils"))
    import rendu
    import teinte
    skin_dir = pack / "RP_Skin_Pack"
    keys = {"peau": (SKIN_COLOR, "peau"), "peau_chaude": (None, "peau"), "peau_froide": (None, "peau"),
            "levres": (None, "levres"), "cheveux": (HAIR_COLOR, "cheveux"), "iris": (IRIS_COLOR, "iris"),
            "tissu": (CLOTH_COLOR, "tissu")}

    def tinted(entry):
        image = np.array(Image.open(skin_dir / entry["path"]).convert("RGBA"))
        tint = entry["tint"]
        if tint == "fixed":
            return Image.fromarray(image)
        color, material = keys[tint]
        if color is None:
            color = teinte.derive(SKIN_COLOR, tint)
        table = np.array(teinte.rampe(color, material), np.uint8)
        image[..., :3] = table[image[..., 0]]
        return Image.fromarray(image)

    def compose(sex, override=None):
        canvas = Image.new("RGBA", (SKIN, SKIN))
        for category in ("body", "underwear", "eyes", "nose", "mouth", "brows"):
            options = [o for o in source[category] if sex in o["layers"]]
            chosen = override[1] if override and override[0] == category else options[0]
            for layer_id in chosen["layers"][sex]:
                canvas.alpha_composite(tinted(manifest[layer_id]))
        return canvas

    def save(image, path):
        path.parent.mkdir(parents=True, exist_ok=True)
        image.save(path, optimize=True)

    def render(quads, target, dist, fov, yaw, size=(THUMB, THUMB)):
        rgb, mask = rendu.rendre(quads, size[0] * 2, size[1] * 2, target, dist, fov, lacet=yaw, fond=(0, 0, 0))
        rgba = np.dstack([rgb, mask.astype(np.uint8) * 255])
        return Image.fromarray(rgba, "RGBA").resize(size, Image.LANCZOS)

    for category in ("body", "underwear", "eyes", "nose", "mouth", "brows"):
        for option in source[category]:
            for sex in option["layers"]:
                skin = compose(sex, (category, option))
                path = out / category / f"{option['id']}_{sex}.png"
                if category in ("body", "underwear"):
                    quads = rendu.quads_joueur(np.array(skin))
                    save(render(quads, (0, 16, 0), 90, 22, 0), path)
                else:
                    top = {"brows": 72, "eyes": 80, "nose": 88, "mouth": 92}[category]
                    unit = SKIN // 512
                    box = (64 * unit, top * unit, 128 * unit, (top + 36) * unit)
                    face = skin.crop(box).resize((THUMB, 72), Image.LANCZOS)
                    square = Image.new("RGBA", (THUMB, THUMB))
                    square.paste(face, (0, 28))
                    save(square, path)

    for item in source["hair"]:
        folder = pack / item["dir"]
        geometry = json.loads((folder / "geometry.json").read_text(encoding="utf-8"))
        base = np.array(Image.open(folder / "textures/base.png").convert("RGBA"))
        table = np.array(teinte.rampe(HAIR_COLOR, "cheveux"), np.uint8)
        base[..., :3] = table[base[..., 0]]
        sex = item["sexes"][0]
        skin = compose(sex)
        shadow = folder / "textures/skin_shadow.png"
        if shadow.exists():
            skin.alpha_composite(skin_sized(shadow))
        quads = rendu.quads_joueur(np.array(skin), parties=("head", "torso"))
        quads += rendu.quads_piece(geometry, base)
        yaw = 40 if item["slot"] == "hair" else 20
        save(render(quads, (0, 26.5, 0), 60, 17, yaw), out / "hair" / f"{item['id']}.png")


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
            image = Image.open(skin / entry["path"]).convert("RGBA")
            assert image.size == (SKIN, SKIN), f"{entry['path']} : {image.size}, {SKIN} attendu"
            png(image, OUT / f"{name}.png")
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
    shutil.rmtree(THUMBS, ignore_errors=True)
    thumbnails(pack, source, manifest, THUMBS)
    total = sum(f.stat().st_size for folder in (OUT, THUMBS) for f in folder.rglob("*") if f.is_file())
    print(f"{len(catalog['hair'])} pièces, {len(copied)} calques, {total / 1e6:.1f} Mo avec les vignettes")


if __name__ == "__main__":
    sys.exit(main())
