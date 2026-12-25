#!/usr/bin/env python3
"""Réduit Noto Emoji (police variable, licence OFL) aux icônes citées dans Catalog.java.

Usage : police.py NotoEmoji.ttf   (https://github.com/google/fonts/tree/main/ofl/notoemoji)
Dépend de fonttools.
"""
import pathlib
import sys

from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont

main = pathlib.Path(__file__).resolve().parent.parent / "app/src/main"
wanted = {ord(c) for c in (main / "java/org/bizen/aiprint/kids/Catalog.java").read_text("utf-8") if ord(c) >= 0x2190}
font = instantiateVariableFont(TTFont(sys.argv[1]), {"wght": 500})
missing = wanted - set(font.getBestCmap())
if missing:
    sys.exit("Icônes absentes de la police : " + " ".join(map(chr, sorted(missing))))
options = subset.Options(layout_features=[], hinting=False, name_IDs=[0, 1, 2, 13, 14])
s = subset.Subsetter(options)
s.populate(unicodes=wanted)
s.subset(font)
font.save(main / "assets/icones.ttf")
print(len(wanted), "icônes")
