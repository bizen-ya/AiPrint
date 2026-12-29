"""Consignes ajoutées à la description pour obtenir une image qui s'imprime bien en noir et blanc."""

import random
import re
from collections import deque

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
    "dragons": (
        "a majestic winged dragon with detailed scales|an old wizard in a long robe casting a spell|an owl on a pile of old books|a griffin|a dragon rider"
        "|a long serpentine eastern dragon in the clouds|a baby dragon hatching from a giant egg|a phoenix with spread wings|a stone giant covered with moss|an alchemist among bubbling flasks|a white stag with glowing antlers",
        "a ruined fortress on a cliff|a smoking volcano|an ancient stone bridge|a mysterious rune portal"
        "|a floating castle|a library with endless shelves|a cave of giant crystals|a stairway into the clouds",
    ),
    "aliens": (
        "an astronaut in a detailed space suit|a sleek humanoid robot|a strange tentacled alien|a young starship pilot|an android explorer"
        "|a round exploration rover|an astronaut floating with a long tether|a luminous space whale|a six-legged alien animal|a satellite with huge solar sails|a tall alien botanist among strange plants",
        "a huge space station|ringed planets|a crashed starship|an alien city with domes"
        "|a giant telescope on a mountain|an asteroid field|a greenhouse under a dome on Mars|a swirling black hole|a forest of giant alien mushrooms",
    ),
    "dinosaurs": (
        "a roaring tyrannosaurus|a charging triceratops|a running velociraptor|a soaring pterodactyl|a teenage girl explorer with a human face and a backpack"
        "|a gigantic long-necked brachiosaurus|a stegosaurus with great back plates|a spinosaurus wading in a river|an ankylosaurus with a club tail|a parasaurolophus calling|a nest with hatching eggs",
        "an erupting volcano|a dense prehistoric jungle|a waterfall|giant fossils"
        "|a tar lake with steam|a prehistoric beach at low tide|a forest of giant ferns|a sky full of falling stars",
    ),
    "dolphins": (
        "a giant squid|a deep-sea diver with a lamp|a manta ray|a hammerhead shark|a leaping orca"
        "|a humpback whale|a huge octopus|a swarm of jellyfish",
        "a sunken galleon|the ruins of a drowned city|a futuristic submarine|a coral reef"
        "|a forest of giant kelp|an underwater volcano|a glass research station on the sea floor|a deep trench with glowing creatures|an arch of coral",
    ),
    "pirates": (
        "a pirate captain in a long coat, holding a treasure map in both hands|a daring girl pirate in a long coat, swinging on a rope|a kraken|an old sailor at the wheel|a parrot in flight"
        "|a monkey stealing a golden crown|a giant sea turtle carrying an island|a ship's cat on a barrel|a cartographer bent over a table of maps|a leaping marlin|a lookout in the crow's nest",
        "a three-masted ship in a storm|a mysterious jungle island|a hidden cave full of gold|an old map and a compass"
        "|a harbor with crooked houses|a ship graveyard in the fog|a waterfall hiding a cave|a lighthouse in a storm|a village on stilts",
    ),
    "unicorns": (
        "a galloping unicorn with a flowing mane|a horse with four legs and large feathered wings|an elf girl playing a harp|a great stag with huge branching antlers|an old enchanter in a long robe"
        "|a dragonfly as big as a horse|a fox with nine tails|a swan with a crown of stars|a tree spirit with a bark face|a moth with moon-patterned wings|a white wolf made of mist",
        "a crystal palace|a giant ancient tree|a waterfall and floating islands|a moonlit lake"
        "|a garden of giant glass flowers|a spiral staircase of roots|a bridge made of rainbow light|a city built in the branches|a labyrinth of hedges",
    ),
    "lions": (
        "a roaring lion|a charging rhinoceros|a leaping cheetah|an old elephant with great tusks|a hot-air balloon"
        "|a tall giraffe seen from below|a herd of zebras in motion|a hippopotamus surfacing|an eagle diving|a chameleon with a coiled tail|a crocodile among reeds",
        "baobab trees|a wide river with crocodiles|a stormy horizon|rocky cliffs"
        "|a great waterfall|a red rock canyon|a dried lake with cracked ground|a termite mound as high as a tower|a night sky full of stars over the plain",
    ),
    "foxes": (
        "a running wolf|a great stag|a sly fox|an owl with spread wings|a young ranger with a lantern|a huge bear"
        "|a lynx on a branch|a wild boar crossing a stream|a giant stag beetle|a badger in its burrow|a flight of crows|a salmon leaping up a waterfall",
        "gigantic twisted trees|a ruined watchtower|a misty river|a rope bridge between trees"
        "|a cabin on giant roots|a clearing with standing stones|a cave behind a waterfall|a forest of giant mushrooms|a frozen lake among fir trees",
    ),
    "cows": (
        "a galloping horse|a proud rooster|a sheepdog at full speed|a young inventor in overalls|a bull|a goat on a roof"
        "|a majestic long-horned ox|a scarecrow in a long coat|a fox near the henhouse|a barn owl in flight|a swarm of bees around a hive|a heavy draft horse",
        "a windmill|a monster tractor|an old barn full of strange machines|a corn maze"
        "|a giant pumpkin field|a watermill with a great wheel|a village market square|a greenhouse full of climbing plants|a stormy wheat field",
    ),
    "penguins": (
        "a polar explorer|a pack of sled dogs|a polar bear|a snowboarder in mid-air|a yeti|a mammoth"
        "|an emperor penguin on a ridge|a narwhal breaking the ice|an arctic fox|a snowy owl|a climber on an ice wall|a whale under transparent ice",
        "an ice cavern|a ship trapped in the ice|the northern lights|jagged snowy mountains"
        "|a research station in a blizzard|a frozen waterfall|a village of igloos|an iceberg shaped like a cathedral|a crevasse with a rope bridge",
    ),
    "Santa Claus": (
        "reindeer flying at full gallop|a daring Santa Claus flying a high-tech sleigh|an elf engineer|a giant nutcracker"
        "|a mechanical reindeer made of gears|a polar bear carrying a lantern|an owl delivering a letter|a snow giant|an old toymaker at the workbench|a wooden rocking horse coming alive",
        "a huge toy factory full of gears|a snowy city by night|a steam train|a giant Christmas tree"
        "|a village inside a snow globe|a clock tower at midnight|a sorting hall full of parcels|a frozen harbor with lit boats|a mountain railway viaduct",
    ),
    "ghosts": (
        "an elegant vampire in a long cape|a transparent ghost in old-fashioned clothes|a werewolf howling|a young ghost hunter with a lantern|a black cat|a mummy"
        "|a bat with huge wings|a scarecrow with a pumpkin head|a crow wearing a monocle|a candlestick walking on its own|an old wizard with a crystal ball|a big spider weaving a detailed web",
        "a haunted manor|a twisted dead forest|an old clock tower|carved pumpkins"
        "|a library with flying books|a spiral staircase leading nowhere|an abandoned amusement park|a foggy canal with a gondola|a greenhouse of carnivorous plants",
    ),
    "toy robots": (
        "a giant mecha robot|a young engineer with goggles|a robot dog|a flying drone|a cyborg skater"
        "|a giant robot gardener covered with flowers|a tiny robot on a huge circuit board|a mechanical bird|a robot musician playing the cello|a walking house on mechanical legs|a mechanical whale in the sky",
        "a futuristic city with towers|a workshop full of machines|a flying train|giant gears"
        "|a robot scrapyard at sunset|a giant assembly line|a clockwork city|an orbital elevator|a laboratory full of screens and cables",
    ),
    "cars": (
        "a racing car drifting|a skateboarder jumping|a motorbike rider|a firefighter in action|a street artist|a parkour runner"
        "|a vintage convertible|a double-decker bus|a huge construction crane|a cargo bike loaded with plants|a helicopter over the roofs|a cat on a window ledge",
        "skyscrapers|a street art wall|an elevated train|a big suspension bridge"
        "|rooftop gardens|an underground station|a night market with lanterns|a tangle of highway ramps|narrow old streets with stairs",
    ),
    "clowns": (
        "a trapeze artist in a long star costume|a fire juggler|a mysterious illusionist in a top hat|a tightrope walker|a leaping tiger"
        "|an elephant with an ornate blanket|a unicyclist on a high wire|a bear on a big ball|a white horse rearing up|a stilt walker in a very long coat|a fortune-teller automaton",
        "a vintage big top|a mirror maze|a roller coaster|an old carousel"
        "|a caravan of painted wagons|a giant Ferris wheel|a circus train crossing a viaduct|an orchestra pit full of instruments|a hall of mechanical puppets",
    ),
    "cupcakes": (
        "a chocolate golem|a young pastry chef with a giant whisk|a gingerbread giant|a candy dragon|a caramel sea monster"
        "|a whale made of whipped cream|a snail with a cinnamon roll shell|a train made of biscuits|an octopus juggling donuts|a candy owl|a waffle robot",
        "a mountain of ice cream|a cake castle|a chocolate river|a forest of candy canes"
        "|a volcano of melted chocolate|a pastry shop as big as a cathedral|a floating island of meringue|a candy factory full of pipes|a sea of milk with cookie boats",
    ),
    "football": (
        "a teenage soccer player in a jersey and shorts kicking a round soccer ball in mid-air|a teenage basketball player in a plain shirt, jumping with a ball|a mountain biker in mid-air|a gymnast in a tracksuit|a climber|a skateboarder jumping"
        "|a wheelchair racer at full speed|a judoka in a white kimono|a rower on a river|a skier jumping|a figure skater in a long coat|a hurdler in a tracksuit",
        "an empty sports field with goals|a skate park|a steep mountain trail|a finish line"
        "|a velodrome|a mountain lake with sailboats|a climbing wall as high as a tower|a snowy slalom slope|a city marathon route seen from above",
    ),
    "sandcastles": (
        "a surfer in a wetsuit on a huge wave|a kitesurfer in a wetsuit|a scuba diver|a sea turtle|a leaping dolphin|a giant crab"
        "|a pelican landing|an octopus in a tide pool|a hermit crab in an ornate shell|a paddler in a long canoe|a huge kite shaped like a ray|a whale tail rising from the sea",
        "a lighthouse on a cliff|a secret cove|a sailing regatta|a palm island"
        "|a gigantic elaborate sandcastle|a pier with old wooden houses|sea caves at low tide|a beach under a sky of stars|a shipwreck covered with shells",
    ),
}
STORIES_TEENS = (
    "a dizzying flight", "the discovery of a secret passage", "the start of a great journey", "an amazing discovery",
    "a sudden giant wave of light", "the arrival of a colossal creature", "a storm is coming", "a mysterious object that glows",
    "a strange machine that goes out of control", "everything speeds up", "a flying machine with big propellers takes off", "a mysterious light in the night",
    "a gigantic leap into the void", "a lost city appears", "a dazzling display of magic", "a journey through a portal between two worlds",
    "a giant door slowly opens", "time stands still, everything hangs in the air", "a river changes its course",
    "a map comes to life", "a secret garden wakes up", "a great migration crosses the sky", "music makes everything dance", "a huge shadow passes over",
    "everything grows to an enormous size", "a message in a bottle arrives", "a bridge builds itself", "stars fall softly to the ground",
)
# Ces cadrages disent déjà où sont les sujets.
PLACED_VIEWS_TEENS = (
    "Dramatic low angle, with one imposing figure in the foreground and a vast landscape behind.",
    "An immense scenery fills the picture, and the subjects look small in it.",
    "Large close-up of the first subject at one side, a vast scenery in the distance.",
    "The first subject is so gigantic that its body winds across the whole picture.",
    "Tiny subjects at the far left, one immense empty sky with a single huge sun.",
)
VIEWS_TEENS = (
    "Wide cinematic view from above, with deep perspective.",
    "Strong diagonal composition, everything rushes across the picture with speed lines.",
    "Several depths: detailed foreground plants in outline, the action in the middle, a huge skyline behind.",
    "Cutaway view: the world above the ground and the secret world below it.",
    "Everything turns in one huge spiral around the center of the picture.",
    "Seen through a big natural arch of rock and leaves that surrounds the scene.",
    "Seen from very high, like an illustrated treasure map with a winding route.",
    "Almost symmetrical composition around one monumental central building.",
    "The scenery changes from left to right, from night to full daylight.",
    "Worm's-eye view from the grass, everything towers up to the sky.",
)
MOODS_TEENS = (
    "long rays of morning sun", "a few big stars and two moons", "swirling mist", "heavy slanting rain", "fresh snow everywhere",
    "strong wind with flying leaves", "a solar eclipse", "enormous sculpted clouds", "a quiet evening with lanterns", "northern lights",
    "a dust storm on the horizon", "clear summer light", "thousands of fireflies", "giant soap bubbles in the air", "a flock of birds everywhere",
)
TWISTS_TEENS = (
    "everything is built from gears and brass pipes", "nature has overgrown everything with giant plants", "islands of rock float in the air",
    "the whole world fits inside a glass bottle", "everything is carved in ancient stone with patterns", "everything is made of folded paper",
    "giant crystals grow everywhere",
    "ancient Egypt style buildings", "old Japanese print scenery with waves and pines", "an ice world with transparent shapes",
    "a jungle temple world", "a world of books, letters and ink", "ordinary world, very realistic", "ordinary world, very realistic",
)
# Toujours du roman graphique, mais pas toujours la même main.
HANDS_TEENS = (
    "confident lines of varied width", "fine parallel hatching like an old engraving", "very clean clear lines of even width, no hatching",
    "bold angular woodcut strokes", "flowing ornamental Art Nouveau curves", "loose energetic brush lines", "precise architectural drawing lines",
    "delicate stippled dots and thin outlines", "sharp dynamic manga ink lines", "rounded sculptural lines with contour hatching",
)
# À deux sujets, sans cette phrase, le moteur en met un à gauche, un à droite, et laisse le milieu vide.
PLACES_TEENS = (
    "The first one is huge in the center, the second one tiny in the distance.",
    "The first one rises gigantic behind the mountains, the second one is small on the ground in front.",
    "The second one is large and close in the center, the first one far away on the horizon.",
    "The first one is large and slightly right of center, the second one small in the middle distance.",
    "The first one crosses the center of the picture, the second one watches from a high place behind it.",
)
LOOK_TEENS = ("Very wide panoramic black and white ink line art for a coloring poster, in the style of an adventure graphic novel, "
              "{hand}, realistic proportions, no gray, no color.")
# Ni « ados », ni « héros », ni « armes », même pour les interdire : le moteur les dessine aussitôt, en troupe équipée.
FRESCO_TEENS = ("Dynamic, epic and stylish, detailed textures and scenery, areas left white to color. Calm and peaceful wonder. "
                "Any clothing is long and loose. Only the subjects listed, each one complete, with a clearly visible head. "
                "The drawing spreads over the whole width, no large solid black areas, and is cropped by the edges of the page. "
                # « No frame » en fait dessiner un.
                "Pure black ink on plain white paper, wordless.")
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


def choose(draw: random.Random, options: tuple[str, ...] | list[str], recent: deque | None, count: int = 1) -> list[str]:
    """Au hasard, mais ce qui n'a pas servi depuis longtemps passe d'abord : tout le choix défile avant une redite."""
    options = draw.sample(list(options), len(options))
    if recent is None:
        return options[:count]
    last = {text: rank for rank, text in enumerate(recent)}
    kept = sorted(options, key=lambda text: last.get(text, -1))[:count]
    recent.extend(kept)
    return kept


def teens(themes: list[str], draw: random.Random, recent: deque | None) -> tuple[str, str]:
    """La scène, puis la façon de la dessiner."""
    heroes, places = [], []
    for theme in themes:
        found = next((v for k, v in TEENS.items() if k in theme), None)
        who, where = found or (re.sub(r"\b(cute|friendly|smiling|cheerful|funny|little) ", "", theme), "")
        # Un seul sujet, parfois, change beaucoup l'image.
        heroes += choose(draw, who.split("|"), recent, 2 if len(themes) == 1 and draw.random() < 0.3 else 1)
        if where:
            places += choose(draw, where.split("|"), recent)
    one = lambda options: choose(draw, options, recent)[0]
    scene = ", ".join(heroes)
    view = one(VIEWS_TEENS + PLACED_VIEWS_TEENS)[:-1]
    if view + "." in VIEWS_TEENS:
        scene += f". {one(PLACES_TEENS)[:-1]}" if len(heroes) == 2 else ", large in the center"
    if places:
        scene += f". Setting: {' and '.join(places)}"
    return (f"{scene}. World: {one(TWISTS_TEENS)}. Atmosphere: {one(MOODS_TEENS)}. What happens: {one(STORIES_TEENS)}. {view}",
            LOOK_TEENS.format(hand=one(HANDS_TEENS)))


def themes_of(description: str) -> list[str]:
    # L'application écrit « on the left, <thème>; on the right, <thème>; in the middle, … » (Fresco.request).
    return [re.sub(r"^on the (left|right), ", "", t) for t in description.strip().replace("a mermaid", "a mermaid in a T-shirt").split("; ") if not t.startswith("in the middle, ")]


def fresco(description: str, age: int, seed: int) -> str:
    """Une fresque nouvelle à chaque tirage : quelques éléments des thèmes demandés, une histoire et une composition."""
    draw = random.Random(seed)
    themes = themes_of(description)
    draw.shuffle(themes)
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


def build(description: str, style: str, age: int = 6, seed: int = 0, recent: deque | None = None) -> str:
    look, rules = STYLES[style]
    if style == "fresque":
        if age == 9:
            description, look = teens(themes_of(description), random.Random(seed), recent)
            rules = FRESCO_TEENS
        else:
            description = fresco(description, age, seed)
    elif rules is SCENE and age == 3:
        rules = SCENE_AGES[3] + SCENE
    elif rules is SCENE and age == 9:
        rules = "Cheerful, gentle and friendly picture. The characters are large. " + SCENE_AGES[9] + PAPER
    return f"{look} Subject: {description.strip()}. {rules}"
