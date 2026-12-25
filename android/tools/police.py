#!/usr/bin/env python3
"""Prépare les icônes et les polices embarquées dans app/src/main/assets.

Usage : police.py NotoEmoji.ttf emojibase-data dossier-google-fonts
- NotoEmoji.ttf : police variable, https://github.com/google/fonts/tree/main/ofl/notoemoji
- emojibase-data : noms des icônes dans chaque langue, paquet npm du même nom
- dossier : un sous-dossier par police, « ofl_pacifico » pour google/fonts/ofl/pacifico, avec sa licence
Dépend de fonttools.
"""
import json
import pathlib
import sys

from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont

# Ordre d'affichage. Le nom du fichier est celui utilisé par creation/Fonts.java.
FONTS = """pacifico lobster bangers luckiestguy chewy bowlbyone caveatbrush permanentmarker indieflower amaticsc
greatvibes shrikhand abrilfatface limelight monoton bungeeshade audiowide fasterone pressstart2p specialelite rye
uncialantiqua creepster mountainsofchristmas""".split()
GROUPS = {0: 0, 1: 1, 3: 2, 4: 3, 5: 4, 6: 5, 7: 6, 8: 7}  # groupes d'emojibase, sans composants ni drapeaux
SKIP = {"🖕", "🔞", "🚬", "🔫", "🍆", "🍑"}  # la tablette sert aussi à un enfant

noto, names, fonts = sys.argv[1], pathlib.Path(sys.argv[2]), pathlib.Path(sys.argv[3])
main = pathlib.Path(__file__).resolve().parent.parent / "app/src/main"
assets = main / "assets"


def reduce(font, unicodes, target):
    options = subset.Options(hinting=False, name_IDs=[0, 1, 2, 13, 14])
    s = subset.Subsetter(options)
    s.populate(unicodes=unicodes)
    s.subset(font)
    font.save(target)


font = instantiateVariableFont(TTFont(noto), {"wght": 500})
known = set(font.getBestCmap())
catalog = {ord(c) for c in (main / "java/org/bizen/aiprint/kids/Catalog.java").read_text("utf-8") if ord(c) >= 0x2190}
if catalog - known:
    sys.exit("Icônes absentes de la police : " + " ".join(map(chr, sorted(catalog - known))))
wanted = set(catalog)
(assets / "icones").mkdir(exist_ok=True)
for language in ("fr", "en", "de", "es", "it"):
    lines = []
    for e in sorted(json.loads((names / language / "data.json").read_text("utf-8")), key=lambda e: e.get("order", 9999)):
        icon = e["emoji"].replace("\ufe0f", "").replace("\ufe0e", "")
        if e.get("group") not in GROUPS or len(icon) != 1 or ord(icon) not in known or icon in SKIP:
            continue
        lines.append("\t".join([str(GROUPS[e["group"]]), icon, e["label"], " ".join(e.get("tags", []))]))
        wanted.add(ord(icon))
    (assets / "icones" / f"{language}.txt").write_text("\n".join(lines) + "\n", "utf-8")
reduce(font, wanted, assets / "icones.ttf")

(assets / "polices").mkdir(exist_ok=True)
latin = set(range(0x20, 0x7F)) | set(range(0xA0, 0x180)) | {0x2019, 0x2018, 0x201C, 0x201D, 0x2026, 0x2013, 0x2014, 0x20AC}
licences = []
for name in FONTS:
    source = next(fonts.glob("*_" + name))
    reduce(TTFont(next(source.glob("*.ttf"))), latin, assets / "polices" / f"{name}.ttf")
    licence = next(source.glob("*.txt")).read_text("utf-8")
    licences.append(f"===== {name}\n{licence}")
(assets / "polices" / "licences.txt").write_text("\n".join(licences), "utf-8")
print(len(lines), "icônes")
