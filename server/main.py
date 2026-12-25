"""Service d'AiPrint : crée des vignettes à partir d'une description."""
import logging
import secrets
from contextlib import asynccontextmanager
from typing import Annotated, Literal

from fastapi import Depends, FastAPI, Header, HTTPException, Request
from fastapi.responses import FileResponse
from pydantic import BaseModel, StringConstraints, field_validator

from . import config, prompts
from .jobs import Job, Manager, QueueFull

logging.basicConfig(level=logging.INFO, format="%(levelname)s %(name)s: %(message)s")
manager = Manager()
state = {"code": b""}


@asynccontextmanager
async def lifespan(_):
    code = config.CODE_FILE.read_text().strip()
    if len(code) < 16:
        raise RuntimeError(f"code d'accès absent ou trop court dans {config.CODE_FILE}")
    state["code"] = normalize(code)
    manager.start()
    yield
    manager.stop()


app = FastAPI(title="AiPrint", lifespan=lifespan, docs_url=None, redoc_url=None, openapi_url=None)


def normalize(code: str) -> bytes:
    """Les tirets, les espaces et les majuscules ne comptent pas : le code est tapé à la main."""
    return code.replace("-", "").replace(" ", "").lower().encode()


def authorized(authorization: Annotated[str, Header()] = "") -> None:
    kind, _, code = authorization.partition(" ")
    if kind.lower() != "bearer" or not secrets.compare_digest(normalize(code), state["code"]):
        raise HTTPException(401, "Code d'accès incorrect.")


def find(id: str) -> Job:
    job = manager.get(id)
    if not job:
        raise HTTPException(404, "Vignette introuvable ou expirée.")
    return job


Access = Depends(authorized)
Found = Annotated[Job, Depends(find)]


class Wish(BaseModel):
    description: Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=400)]
    style: str = "trait"
    age: Literal[prompts.AGES] = 6  # début de la tranche d'âge, pour le mode enfant

    @field_validator("style")
    @classmethod
    def known(cls, style: str) -> str:
        if style not in prompts.STYLES:
            raise ValueError("style inconnu")
        return style


@app.middleware("http")
async def headers(request: Request, call_next):
    response = await call_next(request)
    response.headers["Cache-Control"] = "no-store"
    response.headers["X-Content-Type-Options"] = "nosniff"
    return response


@app.get("/api/health")
def health():
    if not manager.alive:
        raise HTTPException(503, "arrêté")
    return {"ok": True}


@app.get("/api/access", dependencies=[Access])
def access():
    """L'application vérifie son adresse et son code."""
    return {"ok": True}


@app.post("/api/images", status_code=202, dependencies=[Access])
def create(wish: Wish):
    return add(wish.description, wish.style, age=wish.age)


@app.post("/api/characters", status_code=202, dependencies=[Access])
async def character(request: Request, style: str):
    """Change une photo JPEG, envoyée telle quelle, en personnage dessiné. La suite passe par /api/images."""
    if style not in prompts.CHARACTERS:
        raise HTTPException(422, "Style inconnu.")
    photo = bytearray()
    async for part in request.stream():
        photo += part
        if len(photo) > config.MAX_PHOTO:
            raise HTTPException(413, "Photo trop lourde.")
    if not photo.startswith(b"\xff\xd8\xff"):
        raise HTTPException(422, "Photo JPEG attendue.")
    return add("", style, bytes(photo))


def add(description: str, style: str, photo: bytes | None = None, age: int = 6) -> dict:
    try:
        return manager.view(manager.add(description, style, photo, age))
    except QueueFull:
        raise HTTPException(429, "Trop de vignettes en attente. Réessayez plus tard.") from None


@app.get("/api/images/{id}", dependencies=[Access])
def status(job: Found):
    return manager.view(job)


@app.get("/api/images/{id}/image", dependencies=[Access])
def image(job: Found):
    if job.state != "done" or not job.path.exists():
        raise HTTPException(409, "Cette vignette n'est pas prête.")
    return FileResponse(job.path, media_type="image/png")


@app.delete("/api/images/{id}", status_code=204, dependencies=[Access])
def delete(job: Found):
    manager.cancel(job)
