# Page AiPrint de bizen.org

Contenu de https://www.bizen.org/ ajouté pour AiPrint : `aiprint/`, `icones/aiprint.svg`, et `index.html` (la page d'accueil avec l'entrée AiPrint).

Les pages existent en français, anglais, allemand, espagnol et italien. Ne pas modifier les `index.html` de `aiprint/` : ils sont créés par `outils/generer.py`.

- Textes : `outils/textes.json`. Structure de la page : `outils/modele.html`
- Nouvelle version de l'application : remplacer `aiprint/AiPrint.apk`, changer `version` dans `outils/version.json`, puis lancer `python3 outils/generer.py`
- Captures d'écran : `outils/captures.py`, à partir de `android/tools/test.sh` dans chaque langue
- Sitemap : `aiprint/sitemap.xml` est créée par `outils/generer.py`. `sitemap.xml` (index), `sitemap-accueil.xml` et `robots.txt` vont à la racine du site, avec la page d'accueil
- Choix selon le navigateur : `../deploy/httpd-langues.conf`. Le menu de la page permet de changer à la main

Le site interdit le JavaScript, les styles dans la page et les ressources externes (Content-Security-Policy).
