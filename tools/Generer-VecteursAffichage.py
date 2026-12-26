"""Calcule, avec les outils du pack, ce que le portage Java de l'affichage des vêtements doit reproduire.

    python tools/Generer-VecteursAffichage.py <dossier du pack>

Écrit `src/test/resources/clothing/affichage.json` : faces des volumes (`rendu.quads_boite`), cheveux coupés sous un
chapeau (`rendu.quads_cheveux`), pièces ajustées resserrées (`scene.resserrer`), loi des jupes et pas raccourci
(`rendu.loi_jupe`, `rendu.pose`) et pièces dessinées d'une tenue (`scene.habiller`). Les originaux ne sont que lus. Les
coiffures et les géométries sont celles des ressources du mod (copies du pack).
"""
import json
import sys
from pathlib import Path

import numpy as np

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src/main/resources/assets/erinium_roleplay"
OUT = ROOT / "src/test/resources/clothing/affichage.json"

QUADS = ["haut/sweat_capuche", "chapeau/beret", "pantalon/jupe_longue"]
HAIR = [("female/longs/long_01", "chapeau/beret"), ("male/courts/quiff_01", "chapeau/casquette")]
TIGHT = [["pantalon/chino", "haut/chemise_oxford", "sac/besace_cuir", "poignet_gauche/montre_acier"],
         ["haut/robe_boheme", "ceinture/corset_lace", "oreilles/plumes"],
         ["haut/pull_torsades", "veste/parka", "sac/sac_ecolier", "ceinture/chaine_medaillons"],
         ["sac/besace_cuir"]]
SKIRTS = [["pantalon/jupe_longue"], ["pantalon/jupe_patineuse"], ["haut/robe_bal"], ["veste/manteau_laine"],
          ["pantalon/jupe_crayon", "veste/trench"], ["pantalon/jean_droit", "veste/cire"], ["pantalon/jean_droit"]]
DRAWN = [["sous_haut/debardeur_cotele", "pantalon/chino", "haut/chemise_oxford", "ceinture/tressee", "chapeau/beret"],
         ["haut/robe_pull", "chaussettes/collants_opaques", "ceinture/corset_lace", "chapeau/casquette"],
         ["gilet/salopette_jean", "haut/tshirt_poche", "ceinture/cuir"],
         ["sous_haut/brassiere_sport"], ["chaussures/bottes_neige", "chaussettes/socquettes"]]
STRIDE = [0.0, 13.0, 26.0, 45.0, -26.0]


def read_json(path):
    return json.loads(Path(path).read_text(encoding="utf-8"))


def rounded(values):
    return [round(float(v), 4) for v in values]


def main():
    pack = Path(sys.argv[1]).resolve()
    sys.dont_write_bytecode = True
    sys.path.insert(0, str(pack / "outils"))
    from rendu import FACES, loi_jupe, pose, quads_boite, quads_cheveux, euler
    from registre import EMPLACEMENTS, cachee
    from scene import resserrer

    catalog = read_json(ASSETS / "clothing/catalog.json")
    pieces = {p["id"]: p for p in catalog["pieces"]}

    def meta(ident):
        return read_json(pack / "PACK_02_VETEMENTS" / ident / "piece.json")

    def geometry(ident):
        return read_json(ASSETS / "clothing/pieces" / ident / "geometry.json")

    def known(ids):
        missing = [i for i in ids if i not in pieces]
        assert not missing, f"pièces inconnues : {missing}"
        return ids

    identity = {bone: (np.eye(3), np.zeros(3)) for bone in ("head",)}
    out = {"quads": [], "hair": [], "tight": [], "skirts": [], "drawn": []}

    for ident in known(QUADS):
        faces = []
        for c in geometry(ident)["cuboids"]:
            for o, u, v, n, uv, _, _ in quads_boite(c["from"], c["to"], c["uv"], None, euler(*c["rotation"]), c["pivot"]):
                u0, v0, uu, _, _, vv = uv
                corners = [o, o + u, o + u + v, o + v]
                coords = [(u0, v0), (u0 + uu, v0), (u0 + uu, v0 + vv), (u0, v0 + vv)]
                faces.append({"bone": c["bone"], "normal": rounded(n),
                              "corners": [rounded([*p, *t]) for p, t in zip(corners, coords)]})
        out["quads"].append({"piece": ident, "faces": faces})

    for hair, hat in HAIR:
        rule = pieces[hat]["hair"]
        cut = rule["cut"]
        geo = read_json(ASSETS / "appearance/hair" / hair / "geometry.json")
        triangles = []
        for o, u, v, n, uv, _, tri in quads_cheveux(geo, object.__new__(__import__("rendu").Atlas), identity, cut):
            assert tri
            u0, v0, uu, uv_, vu, vv = uv
            points = [o, o + u, o + v]
            coords = [(u0, v0), (u0 + uu, v0 + uv_), (u0 + vu, v0 + vv)]
            triangles.append([x for p, t in zip(points, coords) for x in rounded([*p, *t])])
        out["hair"].append({"hair": hair, "cut": cut, "triangles": triangles})

    for ids in TIGHT:
        known(ids)
        geos = [geometry(i) for i in ids]
        geos = [g for g in geos if g["cuboids"]]
        kept = [i for i in ids if geometry(i)["cuboids"]]
        result = resserrer(geos)
        out["tight"].append({"pieces": ids, "adjusted": [
            {"piece": ident, "cuboids": [{"index": k, "from": rounded(c["from"]), "to": rounded(c["to"]),
                                          "pivot": rounded(c["pivot"])}
                                         for k, c in enumerate(g["cuboids"]) if c.get("ajuste")]}
            for ident, g in zip(kept, result)]})

    def angle(matrix):
        return float(np.degrees(np.arctan2(matrix[2, 1], matrix[1, 1])))

    for ids in SKIRTS:
        known(ids)
        law = loi_jupe([(pieces[i]["slot"], geometry(i)) for i in ids])
        poses = []
        for marche in STRIDE:
            bones = pose(marche, (0, 0), law)
            poses.append({"leg": marche, "right": round(angle(bones["right_leg"][0]), 4),
                          "left": round(angle(bones["left_leg"][0]), 4),
                          "front": round(angle(bones["skirt_front"][0]), 4),
                          "back": round(angle(bones["skirt_back"][0]), 4)})
        out["skirts"].append({"pieces": ids, "law": None if law is None else rounded(law), "poses": poses})

    for ids in DRAWN:
        known(ids)
        worn = [meta(i) for i in ids]
        seen = [m for m in worn if not cachee(m, worn)]
        seen.sort(key=lambda m: EMPLACEMENTS[m["emplacement"]][2])
        hide, cut = False, None
        for m in seen:
            if m["cheveux"] == "cacher":
                hide = True
            elif isinstance(m["cheveux"], list):
                cut = m["cheveux"][1:]
        out["drawn"].append({"pieces": ids, "drawn": [m["id"] for m in seen], "hideHair": hide,
                             "cut": None if hide else cut,
                             "hidesUnderwear": any(m["sous_vetements"] == "cacher" for m in seen),
                             "bareWaist": any("pantalon" in (m["emplacement"], *m["occupe"]) for m in seen)})

    lines = []
    for key, items in out.items():
        body = ",\n".join("  " + json.dumps(i, ensure_ascii=False, separators=(",", ":")) for i in items)
        lines.append(f'"{key}":[\n{body}\n]')
    text = "{\n" + ",\n".join(lines) + "\n}\n"
    json.loads(text)
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(text, encoding="utf-8", newline="\n")
    print(f"{OUT} : {len(text) / 1e3:.0f} ko")


if __name__ == "__main__":
    main()
