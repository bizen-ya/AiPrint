#!/usr/bin/env python3
"""Range dans aiprint/<langue>/ les captures de l'application.

Usage : captures.py <dossier fr> <en> <de> <es> <it>, chacun créé par android/tools/test.sh (LANGUE=de, etc.).
"""
import pathlib
import sys

from PIL import Image

SORTIE = pathlib.Path(__file__).parent.parent / "aiprint"
FOND = (187, 204, 221)  # entre deux impressions d'une même planche

for code, dossier in zip(("fr", "en", "de", "es", "it"), sys.argv[1:], strict=True):
    source, cible = pathlib.Path(dossier), SORTIE / code
    cible.mkdir(exist_ok=True)
    for nom, image, largeur in (("2-texte", "ecran-texte", 640), ("3-image", "ecran-image", 640), ("5-ticket", "ecran-ticket", 640),
                                ("c-tablette-1", "creation-icones", 700), ("c-tablette-3", "creation-page", 700),
                                ("e-tablette-1", "enfant-accueil", 700), ("e-tablette-9", "enfant-themes", 700)):
        i = Image.open(source / f"{nom}.png").convert("RGB")
        i = i.resize((largeur, round(i.height * largeur / i.width)), Image.LANCZOS)
        i.save(cible / f"{image}.webp", quality=82, method=6)
    Image.open(source / "impression.png").convert("1", dither=0).save(cible / "ticket.png", optimize=True)
    for nom, image in (("f-dragons-espace", "enfant-fresque"), ("f-age2-2", "enfant-bd")):
        Image.open(source / f"{nom}.png").convert("1", dither=0).save(cible / f"{image}.png", optimize=True)
    for nom, rang, image in (("e-dessins", 2, "enfant-dragon"), ("e-labyrinthes", 1, "enfant-labyrinthe"),
                             ("e-coloriages", 1, "enfant-rosace"), ("e-diplomes", 2, "enfant-bravo"), ("e-jeux", 0, "enfant-mots")):
        planche = Image.open(source / f"{nom}.png").convert("RGB")
        bas = planche.height
        while planche.getpixel((rang * 606 + 288, bas - 1)) == FOND:
            bas -= 1
        i = planche.crop((rang * 606, 0, rang * 606 + 576, bas))
        if any(c == FOND for _, c in i.getcolors(100000)):
            sys.exit(f"{code}/{image} : découpe à revoir")
        i.convert("1", dither=0).save(cible / f"{image}.png", optimize=True)
