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
FIRST_GUESS = 240  # secondes, avant d'avoir mesuré une première image


class QueueFull(Exception):
    pass


class EngineError(RuntimeError):
    pass


@dataclass
class Job:
    description: str
    style: str
    seed: int
    id: str = field(default_factory=lambda: secrets.token_urlsafe(12))
    state: str = "waiting"  # waiting, running, done, failed, cancelled
    started: float = 0
    ended: float = 0
    cancel: threading.Event = field(default_factory=threading.Event)

    @property
    def path(self) -> Path:
        return config.WORK_DIR / f"{self.id}.png"


def _die_with_parent() -> None:
    ctypes.CDLL(None).prctl(1, signal.SIGKILL)  # PR_SET_PDEATHSIG


class Manager:
    def __init__(self) -> None:
        self.lock = threading.Condition()
        self.waiting: deque[Job] = deque()
        self.jobs: dict[str, Job] = {}
        self.current: Job | None = None
        self.seconds = float(FIRST_GUESS)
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

    def add(self, description: str, style: str) -> Job:
        with self.lock:
            self._clean()
            if len(self.waiting) >= config.MAX_QUEUE:
                raise QueueFull
            job = Job(description, style, secrets.randbelow(2**31))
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
                job.state, job.ended = "cancelled", time.time()
            job.cancel.set()
            if job.state in ("done", "failed"):
                job.path.unlink(missing_ok=True)
                self.jobs.pop(job.id, None)

    def view(self, job: Job) -> dict:
        """État montré à l'application. « remaining » : secondes estimées avant la fin."""
        with self.lock:
            now = time.time()
            left = max(3.0, self.seconds - (now - self.current.started)) if self.current else 0.0
            if job.state == "waiting":
                ahead = self.waiting.index(job)
                return {"id": job.id, "state": "waiting", "remaining": round(left + (ahead + 1) * self.seconds)}
            if job.state == "running":
                return {"id": job.id, "state": "running", "remaining": round(left),
                        "progress": min(0.97, (now - job.started) / self.seconds)}
            return {"id": job.id, "state": job.state}

    def _clean(self) -> None:
        limit = time.time() - config.KEEP_MINUTES * 60
        for job in [j for j in self.jobs.values() if j.ended and j.ended < limit]:
            job.path.unlink(missing_ok=True)
            del self.jobs[job.id]

    def _loop(self) -> None:
        while True:
            with self.lock:
                while not self.waiting and not self.stopping:
                    self.lock.wait(300)
                    self._clean()
                if self.stopping:
                    return
                job = self.current = self.waiting.popleft()
                job.state, job.started = "running", time.time()
            state = "failed"
            try:
                self._draw(job)
                state = "done"
                self.seconds = time.time() - job.started
                log.info("image créée en %.0f s", self.seconds)  # jamais la description
            except EngineError as exc:
                log.error("%s", exc)
            except Exception:
                log.exception("erreur imprévue")
            with self.lock:
                job.state = "cancelled" if job.cancel.is_set() else state
                job.ended = time.time()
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
        command = [
            config.ENGINE,
            "--diffusion-model", str(config.MODELS_DIR / "dit.gguf"),
            "--llm", str(config.MODELS_DIR / "llm.gguf"),
            "--vae", str(config.MODELS_DIR / "vae.safetensors"),
            "--prompt", prompts.build(job.description, job.style),
            "--cfg-scale", "1.0", "--steps", str(config.STEPS), "--seed", str(job.seed),
            "--width", str(config.SIDE), "--height", str(config.SIDE),
            "--output", str(job.path),
        ]
        env = dict(os.environ)
        if device == "cpu":
            env["GGML_VK_VISIBLE_DEVICES"] = ""  # cache tous les GPU
        else:
            command += ["--offload-to-cpu", "--max-vram", config.GPU_GB]
        if config.THREADS:
            command += ["--threads", str(config.THREADS)]
        journal = config.WORK_DIR / "moteur.log"
        begin = time.monotonic()
        with journal.open("wb") as out:
            process = subprocess.Popen(command, stdin=subprocess.DEVNULL, stdout=out, stderr=out, env=env,
                                       preexec_fn=_die_with_parent)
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
            tail = journal.read_text(errors="replace")[-2000:].replace(job.description, "…")
            raise EngineError(f"sd-cli s'est arrêté avec le code {process.returncode} :\n{tail}")
