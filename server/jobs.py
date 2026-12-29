"""File d'attente : une image à la fois, avec le programme sd-cli (stable-diffusion.cpp).

Un processus par image, pour rendre toute la mémoire du GPU à la fin : d'autres services peuvent s'en servir."""
import ctypes
import logging
import os
import secrets
import signal
import subprocess
import threading
import time
from collections import deque
from dataclasses import dataclass, field
from pathlib import Path

from . import config, prompts

log = logging.getLogger("aiprint.jobs")


class QueueFull(Exception):
    pass


class EngineError(RuntimeError):
    pass


@dataclass
class Job:
    description: str
    style: str
    seed: int
    age: int = 6
    device: str = ""  # modèle de l'appareil qui demande
    prompt: str = field(default="", repr=False)
    photo: bytes | None = field(default=None, repr=False)  # effacée dès que le dessin est terminé
    id: str = field(default_factory=lambda: secrets.token_urlsafe(12))
    state: str = "waiting"  # waiting, running, done, failed, cancelled
    started: float = 0
    ended: float = 0
    cancel: threading.Event = field(default_factory=threading.Event)

    @property
    def kind(self) -> str:
        return "photo" if self.photo is not None else "fresque" if self.style in prompts.WIDE else "vignette"

    @property
    def path(self) -> Path:
        return config.WORK_DIR / f"{self.id}.png"

    @property
    def reference(self) -> Path:
        return config.WORK_DIR / f"{self.id}.jpg"


_energy: dict[Path, tuple[float, int]] = {}


def _watts(gauge: Path) -> float | None:
    """Puissance moyenne depuis la mesure précédente, si elle est récente. Les cartes Intel ne donnent qu'un compteur d'énergie."""
    now, joules = time.monotonic(), int(gauge.read_text())
    before = _energy.get(gauge)
    _energy[gauge] = now, joules
    if not before or not 0 < now - before[0] < 30 or joules < before[1]:
        return None
    return (joules - before[1]) / 1e6 / (now - before[0])


def busy() -> str | None:
    """Raison d'attendre : un autre programme de la machine occupe la mémoire ou le GPU. Illisible = libre."""
    try:
        lines = config.MEMINFO.read_text().splitlines()
        free = next(int(line.split()[1]) for line in lines if line.startswith("MemAvailable:")) / 1024**2
        if free < config.MIN_FREE_GB:
            return f"{free:.1f} Gio de mémoire libre"
    except (OSError, ValueError, StopIteration):
        pass
    if config.DEVICE != "cpu":
        for gauge in config.DRM_DIR.glob("card*/device/gpu_busy_percent"):
            try:
                if int(gauge.read_text()) >= config.MAX_GPU_BUSY:
                    return "GPU occupé"
            except (OSError, ValueError):
                pass
        for gauge in config.DRM_DIR.glob("card*/device/hwmon/hwmon*/energy1_input"):
            try:
                watts = _watts(gauge)
            except (OSError, ValueError):
                continue
            if watts is None:
                return "première mesure du GPU"
            if watts >= config.MAX_GPU_WATTS:
                return "GPU occupé"
    return None


def _child() -> None:
    try:  # si la mémoire manque, le noyau arrête le dessin plutôt qu'un autre service
        Path("/proc/self/oom_score_adj").write_text("900")
    except OSError:
        pass
    ctypes.CDLL(None).prctl(1, signal.SIGKILL)  # PR_SET_PDEATHSIG


class Manager:
    def __init__(self) -> None:
        self.lock = threading.Condition()
        self.waiting: deque[Job] = deque()
        self.jobs: dict[str, Job] = {}
        self.current: Job | None = None
        # Idées déjà tirées pour les fresques (nos propres mots, jamais ceux de la demande), pour ne pas les reprendre trop vite.
        self.recent: deque[str] = deque(maxlen=400)
        # Durée de la dernière image de chaque sorte.
        self.seconds = {"vignette": config.FIRST_GUESS, "photo": config.FIRST_GUESS * 1.6, "fresque": config.FIRST_GUESS * 1.6}
        self.reason: str | None = None  # pourquoi le premier dessin attend
        self.devices: dict[str, float] = {}
        self.finished: deque[dict] = deque(maxlen=5)
        self.stopping = False
        self.thread: threading.Thread | None = None

    def start(self) -> None:
        self.stopping = False
        self.waiting.clear()
        self.jobs.clear()
        config.WORK_DIR.mkdir(parents=True, exist_ok=True)
        for old in config.WORK_DIR.iterdir():
            old.unlink()
        self.thread = threading.Thread(target=self._loop, name="images", daemon=True)
        self.thread.start()

    def stop(self) -> None:
        with self.lock:
            self.stopping = True
            if self.current:
                self.current.cancel.set()
            self.lock.notify_all()
        if self.thread:
            self.thread.join(10)

    @property
    def alive(self) -> bool:
        return self.thread is not None and self.thread.is_alive()

    def add(self, description: str, style: str, photo: bytes | None = None, age: int = 6, device: str = "") -> Job:
        with self.lock:
            self._clean()
            if len(self.waiting) >= config.MAX_QUEUE:
                raise QueueFull
            job = Job(description, style, secrets.randbelow(2**31), age, device, photo=photo)
            self.jobs[job.id] = job
            self.waiting.append(job)
            self.lock.notify_all()
            return job

    def get(self, id: str) -> Job | None:
        with self.lock:
            return self.jobs.get(id)

    def cancel(self, job: Job) -> None:
        with self.lock:
            if job in self.waiting:
                self.waiting.remove(job)
                job.state, job.ended, job.photo = "cancelled", time.time(), None
            job.cancel.set()
            if job.state in ("done", "failed"):
                job.path.unlink(missing_ok=True)
                self.jobs.pop(job.id, None)

    def met(self, device: str) -> None:
        with self.lock:
            if device and (device in self.devices or len(self.devices) < 50):
                self.devices[device] = time.time()

    def activity(self) -> dict:
        with self.lock:
            now = time.time()
            self.devices = {name: seen for name, seen in self.devices.items() if now - seen < 600}

            def line(job: Job) -> dict:
                return {**self.view(job), "id": "", "kind": job.kind, "device": job.device}
            return {
                "running": line(self.current) if self.current and self.current.state == "running" else None,
                "waiting": [line(job) for job in self.waiting],
                "reason": self.reason if self.waiting and not self.current else None,
                "finished": [{**d, "ago": round(now - d["ago"])} for d in reversed(self.finished)],
                "devices": [{"name": name, "ago": round(now - seen)}
                            for name, seen in sorted(self.devices.items(), key=lambda d: -d[1])],
            }

    def view(self, job: Job) -> dict:
        """État montré à l'application. « remaining » : secondes estimées avant la fin."""
        with self.lock:
            now = time.time()
            left = max(3.0, self._guess(self.current) - (now - self.current.started)) if self.current else 0.0
            if job.state == "waiting":
                before = list(self.waiting)[:self.waiting.index(job) + 1]
                return {"id": job.id, "state": "waiting", "remaining": round(left + sum(map(self._guess, before)))}
            if job.state == "running":
                return {"id": job.id, "state": "running", "remaining": round(left),
                        "progress": min(0.97, (now - job.started) / self._guess(job))}
            return {"id": job.id, "state": job.state}

    def _guess(self, job: Job) -> float:
        return self.seconds[job.kind]

    def _clean(self) -> None:
        limit = time.time() - config.KEEP_MINUTES * 60
        for job in [j for j in self.jobs.values() if j.ended and j.ended < limit]:
            job.path.unlink(missing_ok=True)
            del self.jobs[job.id]

    def _wait_for_room(self) -> None:
        """Laisse finir les autres services : deux mesures calmes de suite. À appeler avec le verrou."""
        limit, calm, told = time.monotonic() + config.PATIENCE, 0, False
        while self.waiting and not self.stopping and calm < 2 and time.monotonic() < limit:
            reason = busy()
            calm = 0 if reason else calm + 1
            # Juste après un dessin, la carte consomme encore un instant : ce n'est pas un autre programme.
            early = time.monotonic() < limit - config.PATIENCE + 3 * config.ROOM_CHECK
            self.reason = None if not reason or early else "memory" if "mémoire" in reason else "gpu" if reason == "GPU occupé" else self.reason
            if reason and not told:
                log.info("dessin en attente : %s", reason)
                told = True
            if calm < 2:
                self.lock.wait(config.ROOM_CHECK)

    def _loop(self) -> None:
        while True:
            with self.lock:
                while not self.waiting and not self.stopping:
                    self.lock.wait(300)
                    self._clean()
                self._wait_for_room()
                if not self.waiting and not self.stopping:
                    continue  # tout a été annulé pendant l'attente
                if self.stopping:
                    return
                self.reason = None
                job = self.current = self.waiting.popleft()
                job.state, job.started = "running", time.time()
            state, kind = "failed", job.kind
            try:
                self._draw(job)
                state = "done"
                self.seconds[kind] = time.time() - job.started
                log.info("image créée en %.0f s", time.time() - job.started)  # jamais la description
            except EngineError as exc:
                log.error("%s", exc)
            except Exception:
                log.exception("erreur imprévue")
            finally:
                job.reference.unlink(missing_ok=True)
            with self.lock:
                job.state = "cancelled" if job.cancel.is_set() else state
                self.finished.append({"kind": kind, "device": job.device, "state": job.state, "seconds": round(time.time() - job.started),
                                      "ago": time.time()})
                job.ended, job.photo = time.time(), None
                self.current = None

    def _draw(self, job: Job) -> None:
        devices = ["cpu"] if config.DEVICE == "cpu" else ["gpu", "cpu"]
        for device in devices:
            try:
                return self._run(job, device)
            except EngineError as exc:
                if job.cancel.is_set() or device == devices[-1]:
                    raise
                log.warning("échec sur GPU, nouvel essai sur le processeur : %s", exc)

    def _run(self, job: Job, device: str) -> None:
        if not job.prompt:  # le même texte si le dessin est repris sur le processeur
            job.prompt = (prompts.character(job.style, job.seed) if job.photo
                          else prompts.build(job.description, job.style, job.age, job.seed, self.recent))
        width, height = config.WIDE if job.kind == "fresque" else (config.SIDE, config.SIDE)
        command = [
            config.ENGINE,
            "--diffusion-model", str(config.MODELS_DIR / "dit.gguf"),
            "--llm", str(config.MODELS_DIR / "llm.gguf"),
            "--vae", str(config.MODELS_DIR / "vae.safetensors"),
            "--prompt", job.prompt,
            "--cfg-scale", "1.0", "--steps", str(config.STEPS), "--seed", str(job.seed),
            "--width", str(width), "--height", str(height),
            "--output", str(job.path),
        ]
        if job.photo:
            job.reference.write_bytes(job.photo)
            command += ["--ref-image", str(job.reference)]
        env = dict(os.environ)
        if device == "cpu":
            env["GGML_VK_VISIBLE_DEVICES"] = ""  # cache tous les GPU
        else:
            command += ["--max-vram", config.GPU_GB] + (["--offload-to-cpu"] if config.OFFLOAD else [])
        if config.THREADS:
            command += ["--threads", str(config.THREADS)]
        journal = config.WORK_DIR / "moteur.log"
        begin = time.monotonic()
        with journal.open("wb") as out:
            process = subprocess.Popen(command, stdin=subprocess.DEVNULL, stdout=out, stderr=out, env=env,
                                       preexec_fn=_child)
            try:
                while process.poll() is None:
                    if job.cancel.wait(0.5):
                        raise EngineError("annulé")
                    if time.monotonic() - begin > config.TIMEOUT:
                        raise EngineError("le calcul a dépassé la durée maximale")
            finally:
                if process.poll() is None:
                    process.kill()
                    process.wait()
        if process.returncode or not job.path.exists():
            tail = journal.read_text(errors="replace")[-2000:]
            if job.description:
                tail = tail.replace(job.description, "…")
            raise EngineError(f"sd-cli s'est arrêté avec le code {process.returncode} :\n{tail}")
