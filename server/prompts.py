"""Consignes ajoutées à la description pour obtenir une image qui s'imprime bien en noir et blanc."""

COMMON = (
    "Pure black ink on a plain pure white background. One single subject, centered, large, filling the frame, "
    "nothing else around it. No border, no frame, no caption, no signature."
)

STYLES = {
    "trait": "Simple black and white line art, clean bold uniform outlines, coloring book page, no shading, no gray, no color.",
    "autocollant": "Cute kawaii black and white sticker illustration, thick bold outlines, a few solid black areas, no gray, no color.",
    "gravure": "Vintage black and white woodcut engraving, fine hatching lines, high contrast, no gray, no color.",
    "pictogramme": "Minimalist flat solid black silhouette icon, very simple shapes, no gray, no color, no thin details.",
}


def build(description: str, style: str) -> str:
    return f"{STYLES[style]} Subject: {description.strip()}. {COMMON}"
