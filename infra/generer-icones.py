#!/usr/bin/env python3
"""Génère les icônes PWA de Bankroll (monogramme « B » clair sur fond sombre), sans dépendance ni téléchargement.

Usage (depuis la racine du dépôt) :  python3 infra/generer-icones.py
Écrit dans frontend/public : icons/icon-*.png, icons/icon-maskable-*.png, icons/apple-touch-icon.png, favicon.ico.
"""
import struct
import zlib
from pathlib import Path

FOND = (0x0E, 0x11, 0x16)    # --fond de styles.scss
GLYPHE = (0xF2, 0xF4, 0xF8)  # --texte
ACCENT = (0x3D, 0xDC, 0x84)  # --positif : fine barre sous le B
SUR_ECHANTILLONNAGE = 4

# Le « B » tient dans un rectangle centré de 0,34 x 0,46 : bien à l'intérieur de la zone de sécurité « maskable »
# (cercle de rayon 0,4 au centre), donc la même image sert pour les icônes « any » et « maskable ».
X0, X1, Y0, Y1 = 0.33, 0.67, 0.25, 0.71
T = 0.085                     # épaisseur du trait
YM = Y0 + (Y1 - Y0) * 0.48    # barre centrale
XU = X0 + (X1 - X0) * 0.90    # le bol du haut est un peu plus étroit que celui du bas


def dans_bol(x, y, gauche, haut, droite, bas):
    """Rectangle dont les deux coins de droite sont des demi-cercles (bords gauches droits)."""
    if not (gauche <= x <= droite and haut <= y <= bas):
        return False
    r = (bas - haut) / 2
    cx = droite - r
    if x <= cx:
        return True
    return (x - cx) ** 2 + (y - (haut + r)) ** 2 <= r * r


def dans_b(x, y):
    if X0 <= x <= X0 + T and Y0 <= y <= Y1:
        return True
    haut = dans_bol(x, y, X0, Y0, XU, YM + T / 2) and not dans_bol(x, y, X0 + T, Y0 + T, XU - T, YM - T / 2)
    bas = dans_bol(x, y, X0, YM - T / 2, X1, Y1) and not dans_bol(x, y, X0 + T, YM + T / 2, X1 - T, Y1 - T)
    return haut or bas


def dans_barre(x, y):
    return 0.40 <= x <= 0.60 and 0.775 <= y <= 0.795


def couleur(x, y):
    if dans_b(x, y):
        return GLYPHE
    if dans_barre(x, y):
        return ACCENT
    return FOND


def rendre(taille):
    n = SUR_ECHANTILLONNAGE
    lignes = []
    for py in range(taille):
        ligne = bytearray([0])  # filtre PNG « None »
        for px in range(taille):
            r = g = b = 0
            for sy in range(n):
                for sx in range(n):
                    c = couleur((px + (sx + 0.5) / n) / taille, (py + (sy + 0.5) / n) / taille)
                    r, g, b = r + c[0], g + c[1], b + c[2]
            total = n * n
            ligne += bytes((round(r / total), round(g / total), round(b / total)))
        lignes.append(bytes(ligne))
    return png(taille, b"".join(lignes))


def png(taille, brut):
    def bloc(type_, donnees):
        corps = type_ + donnees
        return struct.pack(">I", len(donnees)) + corps + struct.pack(">I", zlib.crc32(corps))

    entete = struct.pack(">IIBBBBB", taille, taille, 8, 2, 0, 0, 0)  # 8 bits, RGB
    return b"\x89PNG\r\n\x1a\n" + bloc(b"IHDR", entete) + bloc(b"IDAT", zlib.compress(brut, 9)) + bloc(b"IEND", b"")


def ico(images):
    """ICO contenant des PNG : [(taille, octets_png), ...]."""
    entete = struct.pack("<HHH", 0, 1, len(images))
    offset = 6 + 16 * len(images)
    repertoire = b""
    for taille, donnees in images:
        repertoire += struct.pack("<BBBBHHII", taille % 256, taille % 256, 0, 0, 1, 32, len(donnees), offset)
        offset += len(donnees)
    return entete + repertoire + b"".join(d for _, d in images)


def main():
    public = Path(__file__).resolve().parent.parent / "frontend" / "public"
    icones = public / "icons"
    icones.mkdir(parents=True, exist_ok=True)
    cache = {}

    def image(taille):
        if taille not in cache:
            cache[taille] = rendre(taille)
        return cache[taille]

    for taille in (72, 96, 128, 144, 152, 192, 384, 512):
        (icones / f"icon-{taille}x{taille}.png").write_bytes(image(taille))
    for taille in (192, 512):
        (icones / f"icon-maskable-{taille}x{taille}.png").write_bytes(image(taille))
    (icones / "apple-touch-icon.png").write_bytes(image(180))
    (public / "favicon.ico").write_bytes(ico([(t, image(t)) for t in (16, 32, 48)]))
    print("Icônes écrites dans", public)


if __name__ == "__main__":
    main()
