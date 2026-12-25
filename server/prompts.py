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


def build(description: str, style: str) -> str:
    look, rules = STYLES[style]
    return f"{look} Subject: {description.strip()}. {rules}"
