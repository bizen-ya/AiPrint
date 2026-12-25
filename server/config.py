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
THREADS = int(os.environ.get("AIPRINT_THREADS", "0"))  # 0 = choisi par le moteur
SIDE = int(os.environ.get("AIPRINT_SIDE", "512"))  # côté de l'image, proche des 576 points de l'imprimante
STEPS = int(os.environ.get("AIPRINT_STEPS", "4"))  # le modèle est prévu pour quatre étapes
TIMEOUT = int(os.environ.get("AIPRINT_TIMEOUT", "1800"))  # secondes par image

MAX_QUEUE = int(os.environ.get("AIPRINT_MAX_QUEUE", "10"))
KEEP_MINUTES = float(os.environ.get("AIPRINT_KEEP_MINUTES", "1440"))

# Photo à changer en personnage, en octets.
MAX_PHOTO = 1000 * 1000
