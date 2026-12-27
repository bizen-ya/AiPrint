"""Consignes ajoutées à la description pour obtenir une image qui s'imprime bien en noir et blanc."""

import random
import re

PAPER = "Pure black ink on a plain pure white background. No border, no frame, no text, no caption, no signature."
SUBJECT = "One single subject, centered, large, filling the frame, nothing else around it. " + PAPER
# Mode enfant : une petite scène, toujours gentille.
SCENE = (
    "Cheerful, gentle and friendly picture for young children. The characters are large and centered, "
    "with a very simple background and a few big details. " + PAPER
)
# Longue frise à colorier. Le moteur, très rapide, redessine presque la même image pour un même texte, quel que soit
# le tirage : c'est donc le texte qui change à chaque fois (voir fresco), avec une histoire et une composition au hasard.
STORIES = (
    "a joyful birthday party with a giant cake", "a noisy parade with drums and trumpets", "a funny race with silly vehicles",
    "a treasure hunt with a big map", "a huge picnic", "a game of hide and seek", "building a wonderful tree house together",
    "a concert on a stage", "a rainy day with umbrellas and big puddles", "a kite festival on a windy day",
    "a pajama party with a pillow fight", "a journey in hot-air balloons", "a costume ball", "a messy cooking day in a giant kitchen",
    "camping around a tent", "a magic show with surprises coming out of a hat", "a day at the fair with a big wheel",
    "blowing giant soap bubbles", "painting a giant wall with brushes and buckets", "a playground with slides and swings",
    "acrobats standing on each other's shoulders", "looking after a garden of gigantic vegetables", "everybody asleep, dreaming",
    "a school day with a funny teacher", "chasing a runaway balloon", "dancing all together", "repairing a crazy flying machine",
    "a snack inside a giant pumpkin house",
)
VIEWS = (
    "One enormous character fills a third of the picture, and its small friends climb and play on it.",
    "Everyone rides on one very long vehicle that crosses the whole picture.",
    "Close-up view: big faces and shoulders peek in from below and from the sides.",
    "Everything floats and flies in the sky among big clouds, without any ground.",
    "A winding path crosses the picture, with small groups met along the way.",
    "A single wide place, with one big scene in the center and curious onlookers around it.",
    "A long bridge crosses the picture, with characters on it, under it and above it.",
    "A big house cut open, with a different funny scene in each room.",
    "Everyone rushes in the same direction, leaping and tumbling, full of movement.",
)
# À 3 ans : deux personnages, un geste simple. Un pluriel ou une histoire compliquée ramène aussitôt une foule.
STORIES_YOUNG = (
    "They share a big cake", "They dance together", "They play with one big ball", "They hold big round balloons", "They sleep side by side",
    "They hug each other", "They blow a few giant soap bubbles", "They splash in one big puddle", "They each lick a big ice cream",
    "They stand under one big umbrella", "They bang on one big drum", "They wave hello",
)
VIEWS_YOUNG = (
    "They stand side by side and fill the whole height of the picture.",
    "They ride in one very long simple boat that crosses the whole picture.",
    "They ride in one very long simple cart that crosses the whole picture.",
    "They float among a few big round clouds.",
    "They face each other, one at each end of the picture.",
    "They run one behind the other across the whole picture.",
)
# De 9 à 12 ans : plus rien de mignon. Chaque thème de l'application, reconnu à un mot, a ses propres sujets.
TEENS = {
    "dragons": ("a majestic winged dragon with detailed scales|an old wizard in a long robe casting a spell|an owl on a pile of old books|a griffin|a dragon rider",
                "a ruined fortress on a cliff|a smoking volcano|an ancient stone bridge|a mysterious rune portal"),
    "aliens": ("an astronaut in a detailed space suit|a sleek humanoid robot|a strange tentacled alien|a young starship pilot|an android explorer",
               "a huge space station|ringed planets|a crashed starship|an alien city with domes"),
    "dinosaurs": ("a roaring tyrannosaurus|a charging triceratops|a running velociraptor|a soaring pterodactyl|a teenage girl explorer with a human face and a backpack",
                  "an erupting volcano|a dense prehistoric jungle|a waterfall|giant fossils"),
    "dolphins": ("a giant squid|a deep-sea diver with a lamp|a manta ray|a hammerhead shark|a sea turtle|a leaping orca",
                 "a sunken galleon|the ruins of a drowned city|a futuristic submarine|a coral reef"),
    "pirates": ("a pirate captain in a long coat, holding a treasure map in both hands|a daring girl pirate in a long coat, swinging on a rope|a kraken|an old sailor at the wheel|a parrot in flight",
                "a three-masted ship in a storm|a mysterious jungle island|a hidden cave full of gold|an old map and a compass"),
    "unicorns": ("a galloping unicorn with a flowing mane|a horse with four legs and large feathered wings|an elf girl playing a harp|a great stag with huge branching antlers|an old enchanter in a long robe",
                 "a crystal palace|a giant ancient tree|a waterfall and floating islands|a moonlit lake"),
    "lions": ("a roaring lion|a charging rhinoceros|a leaping cheetah|an old elephant with great tusks|a hot-air balloon",
              "baobab trees|a wide river with crocodiles|a stormy horizon|rocky cliffs"),
    "foxes": ("a running wolf|a great stag|a sly fox|an owl with spread wings|a young ranger with a lantern|a huge bear",
              "gigantic twisted trees|a ruined watchtower|a misty river|a rope bridge between trees"),
    "cows": ("a galloping horse|a proud rooster|a sheepdog at full speed|a young inventor in overalls|a bull|a goat on a roof",
             "a windmill|a monster tractor|an old barn full of strange machines|a corn maze"),
    "penguins": ("a polar explorer|a pack of sled dogs|a polar bear|a snowboarder in mid-air|a yeti|a mammoth",
                 "an ice cavern|a ship trapped in the ice|the northern lights|jagged snowy mountains"),
    "Santa Claus": ("reindeer flying at full gallop|a daring Santa Claus flying a high-tech sleigh|an elf engineer|a giant nutcracker",
                    "a huge toy factory full of gears|a snowy city by night|a steam train|a giant Christmas tree"),
    "ghosts": ("an elegant vampire in a long cape|a transparent ghost in old-fashioned clothes|a werewolf howling|a young ghost hunter with a lantern|a black cat|a mummy",
               "a haunted manor|a twisted dead forest|an old clock tower|carved pumpkins"),
    "toy robots": ("a giant mecha robot|a young engineer with goggles|a robot dog|a flying drone|a cyborg skater",
               "a futuristic city with towers|a workshop full of machines|a flying train|giant gears"),
    "cars": ("a racing car drifting|a skateboarder jumping|a motorbike rider|a firefighter in action|a street artist|a parkour runner",
             "skyscrapers|a street art wall|an elevated train|a big suspension bridge"),
    "clowns": ("a trapeze artist in a long star costume|a fire juggler|a mysterious illusionist in a top hat|a tightrope walker|a leaping tiger",
               "a vintage big top|a mirror maze|a roller coaster|an old carousel"),
    "cupcakes": ("a chocolate golem|a young pastry chef with a giant whisk|a gingerbread giant|a candy dragon|a caramel sea monster",
                 "a mountain of ice cream|a cake castle|a chocolate river|a forest of candy canes"),
    "football": ("a teenage soccer player in a jersey and shorts kicking a round soccer ball in mid-air|a teenage basketball player in a plain shirt, jumping with a ball|a mountain biker in mid-air|a gymnast in a tracksuit|a climber|a skateboarder jumping",
                 "an empty sports field with goals|a skate park|a steep mountain trail|a finish line"),
    "sandcastles": ("a surfer in a wetsuit on a huge wave|a kitesurfer in a wetsuit|a scuba diver|a sea turtle|a leaping dolphin|a giant crab",
                    "a lighthouse on a cliff|a secret cove|a sailing regatta|a palm island"),
}
STORIES_TEENS = (
    "a dizzying flight", "the discovery of a secret passage", "the start of a great journey", "an amazing discovery",
    "a sudden giant wave of light", "the arrival of a colossal creature", "a storm is coming", "a mysterious object that glows",
    "a strange machine that goes out of control", "everything speeds up", "a flying machine with big propellers takes off", "a mysterious light in the night",
    "a gigantic leap into the void", "a lost city appears", "a dazzling display of magic", "a journey through a portal between two worlds",
)
VIEWS_TEENS = (
    "Dramatic low angle, with one imposing figure in the foreground and a vast landscape behind.",
    "Wide cinematic view from above, with deep perspective.",
    "Strong diagonal composition, everything rushes across the picture with speed lines.",
    "An immense scenery fills the picture, and the subjects look small in it.",
    "Large close-up of the first subject at one side, a vast scenery in the distance.",
    "Several depths: detailed foreground plants in outline, the action in the middle, a huge skyline behind.",
)
LOOK_TEENS = ("Very wide panoramic black and white ink line art for a coloring poster, in the style of an adventure graphic novel, "
              "confident lines of varied width, realistic proportions, no gray, no color.")
# Ni « ados », ni « héros », ni « armes », même pour les interdire : le moteur les dessine aussitôt, en troupe équipée.
FRESCO_TEENS = ("Dynamic, epic and stylish, detailed textures and scenery, areas left white to color. Calm and peaceful wonder. "
                "Any clothing is long and loose. Only the subjects listed, each one alone, complete, with a clearly visible head, far apart from each other. "
                "The drawing spreads over the whole width, no large solid black areas, and runs off all four edges of the page. ") + PAPER
FRESCO_AGES = {
    3: "For a three year old child: only two very large chubby characters, each easy to recognize, with a complete face, two eyes and a big smile, and nobody else. "
       "Thick bold outlines, big plain shapes, very few objects, no patterns, no small details.",
    6: "For a seven year old child: large friendly characters with complete bodies, clear shapes, a few amusing surprises.",
}
FRESCO = "Playful, surprising, gentle and cheerful. The drawing spreads over the whole width. Hair and fur left white, no solid black areas. " + PAPER
# Tranche d'âge, désignée par son début. Sans âge, ou à 6 ans : les consignes habituelles.
AGES = (3, 6, 9)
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


def single(who: str) -> str:
    """« friendly little dinosaurs » devient « one big friendly dinosaur »."""
    noun, *rest = re.split(r" (?=with |in |dressed |playing |under |of |running|cycling|doing )", who, maxsplit=1)
    noun = re.sub(r"^((an?|cute|friendly|smiling|cheerful|funny|little) )+", "", noun)
    if noun == "Santa Claus":
        return noun
    noun = {"children": "child", "fairies": "fairy", "elves": "elf", "foxes": "fox", "snowmen": "snowman", "bus": "bus", "octopus": "octopus",
            "princess": "princess"}.get(noun, noun.removesuffix("s"))
    if rest and rest[0].startswith("of "):  # « of different shapes »
        rest = []
    text = " ".join(["one big friendly", noun, *rest])
    return text.replace("as pirates", "as a pirate").replace("in T-shirts", "in a T-shirt")


def teens(themes: list[str], draw: random.Random) -> str:
    heroes, places = [], []
    for theme in themes:
        found = next((v for k, v in TEENS.items() if k in theme), None)
        who, where = found or (re.sub(r"\b(cute|friendly|smiling|cheerful|funny|little) ", "", theme), "")
        heroes += draw.sample(who.split("|"), min(max(1, 3 - len(themes)), len(who.split("|"))))
        if where:
            places.append(draw.choice(where.split("|")))
    scene = ", ".join(heroes) + (f". Setting: {' and '.join(places)}" if places else "")
    return f"{scene}. What happens: {draw.choice(STORIES_TEENS)}. {draw.choice(VIEWS_TEENS)[:-1]}"


def fresco(description: str, age: int, seed: int) -> str:
    """Une fresque nouvelle à chaque tirage : quelques éléments des thèmes demandés, une histoire et une composition."""
    draw = random.Random(seed)
    # L'application écrit « on the left, <thème>; on the right, <thème>; in the middle, … » (Fresco.request).
    themes = [re.sub(r"^on the (left|right), ", "", t) for t in description.strip().replace("a mermaid", "a mermaid in a T-shirt").split("; ") if not t.startswith("in the middle, ")]
    draw.shuffle(themes)
    if age == 9:
        return teens(themes, draw)
    count = {3: 1, 6: 2}[age] + (len(themes) == 1)
    heroes, things = [], []
    for theme in themes:
        who, _, what = theme.partition(", with ")
        who = re.split(r", | and (?!legs)", who)
        who = who[:1] + ["children " + w if re.match(r"\w+ing\b", w) else w for w in who[1:]]
        heroes += draw.sample(who, min(count, len(who)))
        what = re.split(r", | and ", what) if what else []
        things += draw.sample(what, min(1, len(what)))
    if age == 3:
        place = f", with {things[0]} behind them" if things else ""
        if len(heroes) == 1:
            heroes *= 2
        return f"{' and '.join(map(single, heroes))}{place}. {draw.choice(STORIES_YOUNG)}. {draw.choice(VIEWS_YOUNG)} {FRESCO_AGES[3]}"
    scene = f"{', '.join(heroes)}, all together in one imaginary world" + (f" with {', '.join(things)}" if things else "")
    return f"{scene}. What happens: {draw.choice(STORIES)}. {draw.choice(VIEWS)} {FRESCO_AGES[age]}"


def build(description: str, style: str, age: int = 6, seed: int = 0) -> str:
    look, rules = STYLES[style]
    if style == "fresque":
        description = fresco(description, age, seed)
        if age == 9:
            look, rules = LOOK_TEENS, FRESCO_TEENS
    elif rules is SCENE and age == 3:
        rules = SCENE_AGES[3] + SCENE
    elif rules is SCENE and age == 9:
        rules = "Cheerful, gentle and friendly picture. The characters are large. " + SCENE_AGES[9] + PAPER
    return f"{look} Subject: {description.strip()}. {rules}"
