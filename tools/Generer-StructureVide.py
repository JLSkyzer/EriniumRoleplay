"""Produit le gabarit d'air 5x5x5 des GameTests (format NBT des structures de Minecraft 1.20.1).

Usage, depuis la racine du projet : python tools/Generer-StructureVide.py
"""
import gzip
import pathlib
import struct

TAILLE = 5
VERSION_DES_DONNEES = 3465  # Minecraft 1.20.1
CIBLE = pathlib.Path("src/devcontent/resources/data/erinium_roleplay/structures/vide.nbt")


def nom(texte):
    octets = texte.encode("utf-8")
    return struct.pack(">H", len(octets)) + octets


def entier(cle, valeur):
    return b"\x03" + nom(cle) + struct.pack(">i", valeur)


def texte(cle, valeur):
    return b"\x08" + nom(cle) + nom(valeur)


def liste(cle, type_des_elements, elements):
    return b"\x09" + nom(cle) + bytes([type_des_elements]) + struct.pack(">i", len(elements)) + b"".join(elements)


def compose(*champs):
    return b"".join(champs) + b"\x00"


def entiers(cle, valeurs):
    return liste(cle, 3, [struct.pack(">i", v) for v in valeurs])


def main():
    air = compose(texte("Name", "minecraft:air"))
    blocs = [compose(entier("state", 0), entiers("pos", (x, y, z)))
             for x in range(TAILLE) for y in range(TAILLE) for z in range(TAILLE)]
    racine = b"\x0a" + nom("") + compose(
        entier("DataVersion", VERSION_DES_DONNEES),
        entiers("size", (TAILLE, TAILLE, TAILLE)),
        liste("palette", 10, [air]),
        liste("blocks", 10, blocs),
        liste("entities", 10, []),
    )
    CIBLE.parent.mkdir(parents=True, exist_ok=True)
    with open(CIBLE, "wb") as fichier:
        with gzip.GzipFile(filename="", fileobj=fichier, mode="wb", mtime=0) as compresse:
            compresse.write(racine)
    print(f"{CIBLE} : {TAILLE}x{TAILLE}x{TAILLE}")


if __name__ == "__main__":
    main()
