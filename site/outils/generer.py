#!/usr/bin/env python3
"""Crée les pages aiprint/<langue>/index.html à partir de modele.html, textes.json et version.json.

version.json : « version » de l'APK. Les images de chaque langue viennent de captures.py.
"""
import json
import pathlib
import re

from PIL import Image

ICI = pathlib.Path(__file__).parent
SORTIE = ICI.parent / "aiprint"
SITE = "https://www.bizen.org/aiprint/"
modele = (ICI / "modele.html").read_text()
textes = json.loads((ICI / "textes.json").read_text())
info = json.loads((ICI / "version.json").read_text())
taille = f"{(SORTIE / 'AiPrint.apk').stat().st_size / 1e6:.1f}"
GLOBE = ('<svg viewBox="0 0 24 24" width="20" height="20" aria-hidden="true"><path d="M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18z'
         'M3 12h18M12 3c5 5 5 13 0 18M12 3c-5 5-5 13 0 18"/></svg>')

alternatives = "\n".join(
    [f'<link rel="alternate" hreflang="{l}" href="{SITE}{l}/">' for l in textes]
    + [f'<link rel="alternate" hreflang="x-default" href="{SITE}">'])

for code, t in textes.items():
    liens = "".join(
        f'<li><a href="/aiprint/{l}/" lang="{l}" hreflang="{l}"{" aria-current=page" if l == code else ""}>{d["nom"]}</a></li>'
        for l, d in textes.items())
    v = dict(t, code=code, version=info["version"], alternatives=alternatives)
    v["menu"] = (f'<details class="langues"><summary aria-label="{t["langue"]} : {t["nom"]}">{GLOBE}{t["nom"]}</summary>'
                 f"<ul>{liens}</ul></details>")
    v["detail"] = t["detail"].format(version=info["version"], taille=taille.replace(".", t["virgule"]))
    v["i4"] = t["i4"].format(choisir=t["choisir"])
    v["note"] = f'\n    <p class="detail">{t["note"]}</p>'
    page = re.sub(r"\{\{(\w+)\}\}", lambda m: v[m[1]], modele)
    page = re.sub(r"\{\{taille:([\w.-]+)\}\}", lambda m: 'width="{}" height="{}"'.format(*Image.open(SORTIE / code / m[1]).size), page)
    (SORTIE / code / "index.html").write_text(page)

# Sans la règle Apache, /aiprint/ affiche la page française.
(SORTIE / "index.html").write_text((SORTIE / "fr" / "index.html").read_text())

# Appelé par /sitemap.xml, l'index de tout le site.
liens = "".join(
    f'  <xhtml:link rel="alternate" hreflang="{l}" href="{SITE}{l}/"/>\n' for l in textes
) + f'  <xhtml:link rel="alternate" hreflang="x-default" href="{SITE}"/>\n'
(SORTIE / "sitemap.xml").write_text(
    '<?xml version="1.0" encoding="UTF-8"?>\n'
    '<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9" xmlns:xhtml="http://www.w3.org/1999/xhtml">\n'
    + "".join(f"<url>\n  <loc>{SITE}{l}/</loc>\n{liens}</url>\n" for l in textes)
    + "</urlset>\n")
