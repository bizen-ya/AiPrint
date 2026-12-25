"""Consignes ajoutées à la description pour obtenir une image qui s'imprime bien en noir et blanc."""

import re

PAPER = "Pure black ink on a plain pure white background. No border, no frame, no text, no caption, no signature."
SUBJECT = "One single subject, centered, large, filling the frame, nothing else around it. " + PAPER
# Mode enfant : une petite scène, toujours gentille.
SCENE = (
    "Cheerful, gentle and friendly picture for young children. The characters are large and centered, "
    "with a very simple background and a few big details. " + PAPER
)
# Longue frise à colorier : le moteur laisse vite de grands vides ou dessine un cadre si on ne l'en empêche pas.
FRESCO = (
    "One continuous landscape filled evenly from left to right with six large friendly characters, each doing something "
    "different, with medium-sized scenery between them. Cheerful, gentle, for young children. "
    "No large empty area, no tiny details. " + PAPER
)
# Un seul thème : mieux rempli ainsi. Avec deux thèmes, cette consigne laisse un personnage vide au milieu.
FRESCO_ONE = (
    "One continuous landscape filled evenly from the left edge to the right edge, including the middle. Six to eight large "
    "friendly characters stand at regular intervals, one of them right in the center, each clearly recognizable, with a "
    "complete simple body and two matching eyes, each doing something different, with medium-sized scenery between them. "
    "Cheerful, gentle, for young children. No empty gap, no tiny details, no solid black areas. " + PAPER
)
# Tranche d'âge, désignée par son début. Sans âge, ou à 6 ans : les consignes habituelles.
AGES = (3, 6, 9)
FRESCO_AGES = {
    3: "One continuous, very simple landscape for a three year old child, with only a few of the characters named in the subject. "
       "Each one is very large, chubby and easy to recognize at first glance, with its typical shape, a complete body with a head, "
       "and a big smile. They stand side by side on one plain ground line, evenly spaced from the left edge to the right edge. "
       "Thick bold outlines, big plain shapes to color, only two or three large simple objects behind them, no patterns, no small details, "
       "hair and fur left white, no solid black areas. " + PAPER,
    9: "One continuous, rich and lively landscape for a ten year old child, filled evenly from the left edge to the right edge: "
       "about twelve friendly characters of different sizes, near and far, each doing something funny and different, with detailed scenery, "
       "decorative patterns on clothes and buildings and many amusing details to discover and color. Clean medium outlines. "
       "No empty gap, no solid black areas. " + PAPER,
}
SCENE_AGES = {
    3: "For a three year old child: extremely simple big round shapes, very thick outlines, no background, very few details. ",
    9: "For a ten year old child: a detailed lively scene, with one continuous background landscape behind the characters, "
       "patterns on their clothes and objects, and many amusing details to color, none of them tiny. ",
}

STYLES = {
    "trait": ("Simple black and white line art, clean bold uniform outlines, coloring book page, no shading, no gray, no color.", SUBJECT),
    "autocollant": ("Cute kawaii black and white sticker illustration, thick bold outlines, a few solid black areas, no gray, no color.", SUBJECT),
    "gravure": ("Vintage black and white woodcut engraving, fine hatching lines, high contrast, no gray, no color.", SUBJECT),
    "pictogramme": ("Minimalist flat solid black silhouette icon, very simple shapes, no gray, no color, no thin details.", SUBJECT),
    "coloriage": ("Children's coloring book page, clean bold uniform black outlines, large empty white areas to color, no shading, no gray, no color.", SCENE),
    "mignon": ("Cute kawaii black and white illustration, thick bold outlines, big eyes, a few solid black areas, no gray, no color.", SCENE),
    "fresque": ("Very wide panoramic children's coloring book frieze, clean bold uniform black outlines, large white areas to color, no shading, no gray, no color.", FRESCO),
}
WIDE = ("fresque",)  # styles dessinés en panorama

# Photo changée en personnage : la photo est donnée au moteur comme image de référence.
KEEP = "Keep the pose, the hairstyle, the glasses and the smile recognizable."
CHARACTERS = {
    "manga": ("a manga hero with big expressive eyes and dynamic hair, clean manga ink drawing", KEEP),
    "animal": (
        "a cute cartoon {animal} standing like a human. The head is entirely a {animal} head, with animal ears, "
        "muzzle and fur, no human face and no human skin",
        "Keep only the pose, the clothes and the glasses if there are any.",
    ),
    "bd": (
        "a funny comic strip character with a big head and a small body, a large round potato nose, simple dot eyes "
        "and a huge smile, exaggerated cartoon proportions, in classic Franco-Belgian comic style, not a realistic portrait",
        "Keep only the hairstyle and the glasses if there are any.",
    ),
    "superheros": ("a friendly superhero with a mask, a cape and a simple star emblem, comic book ink drawing", KEEP),
    "pirate": ("a cheerful cartoon pirate with a pirate hat and a small parrot on the shoulder", KEEP),
    "astronaute": ("a cheerful cartoon astronaut in a space suit with an open helmet, a few stars around", KEEP),
    "robot": (
        "a cute cartoon toy robot, entirely made of metal. The head is a rounded metal box with two big round lamp eyes, "
        "a small speaker grille instead of a mouth, no nose, bolts and one antenna",
        "Keep only the glasses if there are any, and suggest the hair with a few curly metal springs.",
    ),
    "magicien": ("a cheerful cartoon wizard with a pointed hat, a robe and a magic wand", KEEP),
}
# Un animal différent selon le tirage.
ANIMALS = ("fox", "cat", "bear", "rabbit", "lion", "panda", "wolf", "tiger", "koala", "dog")


def character(style: str, seed: int) -> str:
    look, keep = CHARACTERS[style]
    look = look.format(animal=ANIMALS[seed % len(ANIMALS)])
    return (
        f"Turn the person in this photo into {look}. {keep} "
        "Head and shoulders, fully dressed, friendly, suitable for young children. "
        f"Black and white line drawing with bold clean outlines, no shading, no gray, no color. Remove the background. {PAPER}"
    )


def shorter(description: str) -> str:
    """Pour les petits : l'application énumère trop de choses, on garde les premières de chaque thème."""
    parts = description.split("; ")
    for i, part in enumerate(parts):
        side = re.match(r"on the (?:left|right), |", part).group()
        heroes, _, things = part[len(side):].partition(", with ")
        if part.startswith("in the middle, "):
            parts[i] = ", ".join(part.split(", ")[:2])
            continue
        kept = re.split(r", | and ", heroes)[:1 if side else 2]
        parts[i] = side + " and ".join(kept) + (", with " + re.split(r", | and ", things)[0] if things else "")
    return "; ".join(parts)


def build(description: str, style: str, age: int = 6) -> str:
    look, rules = STYLES[style]
    if style == "fresque" and not description.startswith("on the left, "):  # voir Fresco.request dans l'application
        rules = FRESCO_ONE
    if style == "fresque":
        rules = FRESCO_AGES.get(age, rules)
        if age == 3:
            description = shorter(description)
    elif rules is SCENE and age == 3:
        rules = SCENE_AGES[3] + SCENE
    elif rules is SCENE and age == 9:
        rules = "Cheerful, gentle and friendly picture. The characters are large. " + SCENE_AGES[9] + PAPER
    return f"{look} Subject: {description.strip()}. {rules}"
