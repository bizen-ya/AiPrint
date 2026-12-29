"""Réglages, tous modifiables par variable d'environnement."""
import os
from pathlib import Path

# Code d'accès que l'application Android doit présenter
CODE_FILE = Path(os.environ.get("AIPRINT_CODE_FILE", "/secrets/code"))

ENGINE = os.environ.get("AIPRINT_ENGINE", "sd-cli")
MODELS_DIR = Path(os.environ.get("AIPRINT_MODELS_DIR", "/models"))
WORK_DIR = Path(os.environ.get("AIPRINT_WORK_DIR", "/tmp/aiprint"))  # rien n'est gardé après un redémarrage

DEVICE = os.environ.get("AIPRINT_DEVICE", "gpu")  # « gpu », avec le processeur en secours, ou « cpu »
GPU_GB = os.environ.get("AIPRINT_GPU_GB", "4")  # mémoire GPU utilisable, en Gio
OFFLOAD = os.environ.get("AIPRINT_OFFLOAD", "1") != "0"  # range les modèles en mémoire vive entre deux étapes : utile sous 8 Gio de mémoire GPU
THREADS = int(os.environ.get("AIPRINT_THREADS", "0"))  # 0 = choisi par le moteur
SIDE = int(os.environ.get("AIPRINT_SIDE", "512"))  # côté de l'image, proche des 576 points de l'imprimante
WIDE = (1536, 384)  # fresque ; en 1024 x 384, le moteur dessine un cadre vide au lieu d'un paysage
STEPS = int(os.environ.get("AIPRINT_STEPS", "4"))  # le modèle est prévu pour quatre étapes
FIRST_GUESS = float(os.environ.get("AIPRINT_FIRST_GUESS", "240"))  # durée annoncée, en secondes, avant d'avoir mesuré une première image
TIMEOUT = int(os.environ.get("AIPRINT_TIMEOUT", "1800"))  # secondes par image

MAX_QUEUE = int(os.environ.get("AIPRINT_MAX_QUEUE", "10"))
KEEP_MINUTES = float(os.environ.get("AIPRINT_KEEP_MINUTES", "1440"))

# Photo à changer en personnage, en octets.
MAX_PHOTO = 1000 * 1000

# Partage de la machine : un dessin ne commence que si les autres services laissent assez de place.
MIN_FREE_GB = float(os.environ.get("AIPRINT_MIN_FREE_GB", "6.5"))  # mémoire libre exigée, en Gio
MAX_GPU_BUSY = int(os.environ.get("AIPRINT_MAX_GPU_BUSY", "40"))  # occupation du GPU tolérée, en %
MAX_GPU_WATTS = float(os.environ.get("AIPRINT_MAX_GPU_WATTS", "80"))  # carte Intel : consommation tolérée, faute d'occupation lisible
PATIENCE = float(os.environ.get("AIPRINT_PATIENCE", "1800"))  # secondes d'attente avant d'essayer quand même
ROOM_CHECK = float(os.environ.get("AIPRINT_ROOM_CHECK", "2"))  # secondes entre deux mesures
MEMINFO = Path(os.environ.get("AIPRINT_MEMINFO", "/proc/meminfo"))
DRM_DIR = Path(os.environ.get("AIPRINT_DRM_DIR", "/sys/class/drm"))
