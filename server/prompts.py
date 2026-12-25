"""Consignes ajoutées à la description pour obtenir une image qui s'imprime bien en noir et blanc."""

PAPER = "Pure black ink on a plain pure white background. No border, no frame, no text, no caption, no signature."
SUBJECT = "One single subject, centered, large, filling the frame, nothing else around it. " + PAPER
# Mode enfant : une petite scène, toujours gentille.
SCENE = (
    "Cheerful, gentle and friendly picture for young children. The characters are large and centered, "
    "with a very simple background and a few big details. " + PAPER
)

STYLES = {
    "trait": ("Simple black and white line art, clean bold uniform outlines, coloring book page, no shading, no gray, no color.", SUBJECT),
    "autocollant": ("Cute kawaii black and white sticker illustration, thick bold outlines, a few solid black areas, no gray, no color.", SUBJECT),
    "gravure": ("Vintage black and white woodcut engraving, fine hatching lines, high contrast, no gray, no color.", SUBJECT),
    "pictogramme": ("Minimalist flat solid black silhouette icon, very simple shapes, no gray, no color, no thin details.", SUBJECT),
    "coloriage": ("Children's coloring book page, clean bold uniform black outlines, large empty white areas to color, no shading, no gray, no color.", SCENE),
    "mignon": ("Cute kawaii black and white illustration, thick bold outlines, big eyes, a few solid black areas, no gray, no color.", SCENE),
}

# Photo changée en personnage : la photo est donnée au moteur comme image de référence.
CHARACTERS = {
    "manga": "a manga hero with big expressive eyes and dynamic hair, clean manga ink drawing",
    "animal": "a cute cartoon animal character that has the same hairstyle, clothes and expression",
    "bd": "a funny comic strip character with a round nose and a big smile, in classic Franco-Belgian comic style",
    "superheros": "a friendly superhero with a mask, a cape and a simple star emblem, comic book ink drawing",
    "pirate": "a cheerful cartoon pirate with a pirate hat and a small parrot on the shoulder",
    "astronaute": "a cheerful cartoon astronaut in a space suit with an open helmet, a few stars around",
    "robot": "a friendly cartoon robot with the same hairstyle and accessories, made of simple rounded shapes",
    "magicien": "a cheerful cartoon wizard with a pointed hat, a robe and a magic wand",
}


def character(style: str) -> str:
    return (
        f"Redraw the person in this photo as {CHARACTERS[style]}. Keep the pose, the hairstyle, the glasses and the smile "
        "recognizable. Head and shoulders, fully dressed, friendly, suitable for young children. "
        f"Black and white line drawing with bold clean outlines, no shading, no gray, no color. Remove the background. {PAPER}"
    )


def build(description: str, style: str) -> str:
    look, rules = STYLES[style]
    return f"{look} Subject: {description.strip()}. {rules}"
