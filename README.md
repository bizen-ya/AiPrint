# AiPrint

Une application Android sans publicité pour la mini-imprimante thermique Phomemo M02 Pro, et un petit service facultatif qui dessine des vignettes par IA sur votre propre serveur.

| Dossier | Contenu |
| --- | --- |
| [`android/`](android/) | L'application. Voir [son README](android/README.md) pour la construire ou ajouter une imprimante |
| `server/` | Le service de vignettes (FastAPI) |
| `deploy/` | Installation du service avec Podman et httpd |
| `tests/` | Tests du service |

L'application parle français, anglais, allemand, espagnol et italien.

Une liste partagée depuis une autre application, Google Keep par exemple, devient une liste à cocher sur le ticket.

## Le mode enfant

Pensé pour un enfant de 8 ans, avec un accès réduit à l'essentiel :

- quatre onglets : créer, dessins, activités et mes dessins
- des dessins par thème, des rosaces à colorier, des labyrinthes, des jeux, des étiquettes, des diplômes et des marque-pages, tous disponibles sans connexion
- une longue fresque à colorier et à compléter, dessinée par l'application à partir d'un ou deux mots, nouvelle à chaque fois et sans connexion ; ou, au choix, dessinée par le service en trente secondes à quatre minutes selon la carte graphique
- des mots illustrés à combiner, que le service dessine. Aucun texte libre ne part au serveur
- un petit bouton pour le prénom et la tranche d'âge (3-5, 6-8 ou 9-12 ans), qui adapte les fresques, les labyrinthes, les jeux et les dessins inventés. Le prénom ne quitte pas l'appareil
- un bouton « Mode normal » pour en sortir ; l'application se rouvre dans le dernier mode utilisé
- « Ma photo » : une vraie photo, prise ou choisie sur l'appareil, imprimée telle quelle, en polaroïd (prénom et date) ou dans un cadre étoilé. Sans IA ni serveur : elle ne quitte pas l'appareil et l'application n'en garde pas de copie

Thèmes et mots se trouvent dans [`Catalog.java`](android/app/src/main/java/org/bizen/aiprint/kids/Catalog.java). Après avoir ajouté un mot, traduisez-le dans [`enfant.tsv`](android/app/src/main/assets/enfant.tsv) ; après une icône, relancez `android/tools/police.py`.

## Le mode création

Une page libre où l'on pose des icônes et des textes, à déplacer, agrandir et tourner au doigt : 1 366 icônes avec recherche, 24 polices décoratives, des cadres. Sans connexion. `android/tools/police.py` prépare les icônes et les polices.

## Le service de vignettes

L'application envoie une description, le serveur dessine une image de 512 × 512 px en noir et blanc, l'application l'ajoute au ticket. Tout se passe sur le serveur : aucun service en ligne, aucune clé payante.

- Modèle : FLUX.2 klein 4B, avec le moteur stable-diffusion.cpp, sur GPU via Vulkan, sinon sur processeur
- Une image à la fois ; les autres attendent leur tour
- Un seul code d'accès, partagé par vos appareils
- L'écran « Serveur » montre les dessins en cours, la file d'attente, les derniers dessins et les appareils actifs (modèle de l'appareil, gardé en mémoire dix minutes). Jamais ce qui est dessiné
- Une photo peut être changée en personnage dessiné. Elle est effacée du serveur dès que le dessin est terminé
- L'application va chercher l'image même fermée, prévient par une notification et la garde dans « Mes images » (200 par mode au plus, sur l'appareil)
- Les descriptions ne sont jamais écrites dans le journal. Les images restent en mémoire, un jour au plus

### Installer

Avec Podman sans root, depuis le dossier du dépôt :

```sh
podman build -t aiprint .
python3 -c 'import secrets; c = "".join(secrets.choice("abcdefghjkmnpqrstuvwxyz23456789") for _ in range(16)); print("-".join(c[i:i+4] for i in range(0, 16, 4)), end="")' \
  | podman secret create aiprint-code -
cp deploy/aiprint.container ~/.config/containers/systemd/
systemctl --user daemon-reload
systemctl --user start aiprint
```

La construction compile le moteur (15 à 40 minutes, sauf s'il est déjà dans le cache de Podman) et télécharge 5,1 Go de modèles.

Pour lire le code à saisir dans l'application :

```sh
podman secret inspect --showsecret --format '{{.SecretData}}' aiprint-code
```

Le service n'écoute que sur `127.0.0.1:8091` et ne fait pas de HTTPS. [`deploy/httpd-aiprint.conf`](deploy/httpd-aiprint.conf) le publie sous `https://votre-domaine/aiprint/api/` avec Apache httpd. Dans l'application : menu ⋮, « Serveur des vignettes », adresse `votre-domaine/aiprint` ; le même écran montre l'état de la connexion et permet de se déconnecter. Sans serveur, les boutons qui en dépendent sont grisés.

### Réglages

| Variable | Défaut | Rôle |
| --- | --- | --- |
| `AIPRINT_DEVICE` | `gpu` | `cpu` : ne pas utiliser le GPU. Avec `gpu`, le processeur prend le relais en cas d'échec |
| `AIPRINT_GPU_GB` | `4` | Mémoire GPU utilisable, en Gio |
| `AIPRINT_OFFLOAD` | `1` | `0` : garder les modèles sur la carte, plus rapide, à partir de 8 Gio de mémoire GPU |
| `AIPRINT_FIRST_GUESS` | `240` | Durée annoncée avant la première image, en secondes |
| `AIPRINT_MAX_GPU_WATTS` | `80` | Carte Intel : au-delà de cette consommation, le service attend que l'autre programme ait fini |
| `AIPRINT_SIDE` | `512` | Côté de l'image, en pixels |
| `AIPRINT_STEPS` | `4` | Étapes de calcul |
| `AIPRINT_TIMEOUT` | `1800` | Durée maximale d'une image, en secondes |
| `AIPRINT_MAX_QUEUE` | `10` | Images en attente au maximum |
| `AIPRINT_KEEP_MINUTES` | `1440` | Durée de conservation d'une image |
| `AIPRINT_MIN_FREE_GB` | `6.5` | Mémoire libre exigée avant de commencer un dessin, en Gio |
| `AIPRINT_MAX_GPU_BUSY` | `40` | Occupation du GPU tolérée avant de commencer, en % |
| `AIPRINT_PATIENCE` | `1800` | Attente maximale d'une machine libre, en secondes |

Si d'autres services partagent la machine, AiPrint attend qu'ils aient fini avant de dessiner.

### Tester

```sh
python3 -m venv .venv && .venv/bin/pip install -r requirements.txt httpx
.venv/bin/python tests/test_server.py
```

## Crédits

[FLUX.2 klein 4B](https://huggingface.co/black-forest-labs/FLUX.2-klein-4B) de Black Forest Labs et [Qwen3 4B](https://huggingface.co/Qwen/Qwen3-4B) (licence Apache 2.0), [stable-diffusion.cpp](https://github.com/leejet/stable-diffusion.cpp) (licence MIT), [ZXing](https://github.com/zxing/zxing) (licence Apache 2.0), [Noto Emoji](https://github.com/googlefonts/noto-emoji) (licence SIL OFL 1.1), noms des icônes : [Emojibase](https://emojibase.dev) (licence MIT). L'interface utilise la police [Figtree](https://github.com/erikdkennedy/figtree) (licence SIL OFL 1.1). Les polices décoratives viennent de Google Fonts ; leurs licences sont dans [`licences.txt`](android/app/src/main/assets/polices/licences.txt).
