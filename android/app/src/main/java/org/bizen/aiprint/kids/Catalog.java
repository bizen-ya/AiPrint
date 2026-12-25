package org.bizen.aiprint.kids;

import android.content.Context;
import java.util.List;
import java.util.Locale;
import org.bizen.aiprint.R;

/**
 * Contenu du mode enfant : thèmes de dessins et mots à combiner. Les icônes viennent de Noto Emoji.
 * Chaque texte français doit avoir ses traductions dans assets/enfant.tsv.
 */
public final class Catalog {
    private Catalog() {}

    /** Un dessin : son icône et son nom. */
    public static final class Drawing {
        public final String icon, name;

        Drawing(String spec) {
            int space = spec.indexOf(' ');
            icon = spec.substring(0, space);
            name = spec.substring(space + 1);
        }
    }

    public static final class Theme {
        public final String icon, name;
        public final Drawing[] drawings;

        Theme(String icon, String name, String... specs) {
            this.icon = icon;
            this.name = name;
            drawings = new Drawing[specs.length];
            for (int i = 0; i < specs.length; i++) drawings[i] = new Drawing(specs[i]);
        }
    }

    /** Un mot à combiner : ce que lit l'enfant, et ce que reçoit le dessinateur du serveur. */
    public static final class Word {
        public final String icon, french, english;

        Word(String icon, String french, String english) {
            this.icon = icon;
            this.french = french;
            this.english = english;
        }
    }

    public static final Theme[] THEMES = {
        new Theme("🐱", "Animaux", "🐶 Chien", "🐱 Chat", "🐰 Lapin", "🦊 Renard", "🐻 Ours", "🐼 Panda", "🦁 Lion",
                "🐯 Tigre", "🐸 Grenouille", "🐵 Singe", "🐷 Cochon", "🐮 Vache", "🐴 Cheval", "🐘 Éléphant", "🦒 Girafe",
                "🐢 Tortue", "🐧 Pingouin", "🐨 Koala", "🦉 Hibou", "🦔 Hérisson", "🐿 Écureuil", "🐍 Serpent",
                "🦋 Papillon", "🐞 Coccinelle", "🐝 Abeille", "🐌 Escargot"),
        new Theme("🦖", "Dinosaures", "🦖 Tyrannosaure", "🦕 Diplodocus", "🥚 Œuf", "🌋 Volcan", "🦴 Os", "🐾 Empreintes",
                "🐊 Crocodile", "🦎 Lézard", "🦣 Mammouth", "🌿 Fougère", "🌴 Palmier", "🐉 Dragon"),
        new Theme("🚀", "Espace", "🚀 Fusée", "🛸 Soucoupe", "👽 Extraterrestre", "👾 Monstre", "🪐 Saturne", "🌍 Terre",
                "🌙 Lune", "🌞 Soleil", "🌟 Étoile", "🌠 Étoile filante", "☄ Comète", "🛰 Satellite", "🔭 Télescope", "🤖 Robot"),
        new Theme("🦄", "Licornes et fées", "🦄 Licorne", "🧚 Fée", "🌈 Arc-en-ciel", "🪄 Baguette magique", "👸 Princesse",
                "🧜 Sirène", "👑 Couronne", "💎 Diamant", "🔮 Boule magique", "🦢 Cygne", "🌸 Fleur", "🦋 Papillon", "🧞 Génie",
                "💖 Cœur"),
        new Theme("🦜", "Pirates", "🦜 Perroquet", "☠ Tête de pirate", "🗺 Carte au trésor", "🧭 Boussole", "💰 Trésor",
                "🪙 Pièce d'or", "⛵ Voilier", "⚓ Ancre", "🏝 Île", "🗝 Clé", "🔭 Longue-vue", "🐙 Pieuvre"),
        new Theme("🏰", "Chevaliers et dragons", "🏰 Château", "🐉 Dragon", "🐲 Tête de dragon", "🛡 Bouclier", "⚔ Épées",
                "👑 Couronne", "🐴 Cheval", "🧙 Magicien", "🤴 Prince", "📜 Parchemin", "🏹 Arc", "🗝 Clé"),
        new Theme("🐬", "Océan", "🐬 Dauphin", "🐳 Baleine", "🦈 Requin", "🐙 Pieuvre", "🐠 Poisson", "🐡 Poisson-globe",
                "🦀 Crabe", "🦞 Homard", "🦑 Calmar", "🐚 Coquillage", "🦭 Phoque", "🐢 Tortue", "🌊 Vague", "🚢 Bateau"),
        new Theme("🤖", "Véhicules et robots", "🤖 Robot", "🚗 Voiture", "🏎 Voiture de course", "🚓 Police", "🚒 Pompiers",
                "🚑 Ambulance", "🚜 Tracteur", "🚂 Train", "🚁 Hélicoptère", "✈ Avion", "🚲 Vélo", "🏍 Moto", "🚌 Bus",
                "🚚 Camion", "🛴 Trottinette", "🚢 Bateau"),
        new Theme("⚽", "Sport", "⚽ Football", "🏀 Basket", "🎾 Tennis", "🏐 Volley", "🏉 Rugby", "🏓 Ping-pong",
                "🏸 Badminton", "🥋 Judo", "🚴 Cyclisme", "🏊 Natation", "🤸 Gymnastique", "⛸ Patinage", "🎿 Ski",
                "🛹 Skateboard", "🏆 Coupe", "🥇 Médaille"),
        new Theme("🧁", "Gourmandises", "🧁 Cupcake", "🎂 Gâteau", "🍰 Part de gâteau", "🍩 Donut", "🍪 Cookie", "🍫 Chocolat",
                "🍬 Bonbon", "🍭 Sucette", "🍦 Glace", "🥞 Crêpes", "🍕 Pizza", "🍿 Popcorn", "🍓 Fraise", "🍉 Pastèque",
                "🍒 Cerises", "🍍 Ananas"),
        new Theme("🎄", "Saisons et fêtes", "🎄 Sapin", "🎅 Père Noël", "⛄ Bonhomme de neige", "❄ Flocon", "🎁 Cadeau",
                "🔔 Cloche", "🎂 Anniversaire", "🎈 Ballon", "🎉 Fête", "🎃 Citrouille", "👻 Fantôme", "🐣 Poussin",
                "🌷 Tulipe", "🌻 Tournesol", "🍁 Feuille", "🍄 Champignon"),
        new Theme("🎸", "Musique et cirque", "🎸 Guitare", "🥁 Tambour", "🎺 Trompette", "🎹 Piano", "🎻 Violon", "🎤 Micro",
                "🎪 Cirque", "🤡 Clown", "🤹 Jongleur", "🎩 Chapeau", "🎨 Peinture", "🎠 Manège"),
        new Theme("🤪", "Têtes rigolotes", "😀 Content", "😂 Mort de rire", "😎 Trop cool", "🤪 Fou", "😴 Endormi",
                "🤩 Émerveillé", "🥳 En fête", "🤠 Cow-boy", "😺 Chat content", "🙈 Singe timide", "🤓 Intello", "💩 Caca rigolo"),
    };

    public static final Word[] WHO = {
        new Word("🐱", "un chat", "a cute cat"), new Word("🐶", "un chien", "a cute puppy"),
        new Word("🦄", "une licorne", "a cute unicorn"), new Word("🐉", "un dragon", "a friendly little dragon"),
        new Word("🦖", "un dinosaure", "a friendly little T-rex dinosaur"), new Word("🤖", "un robot", "a friendly robot"),
        new Word("👽", "un extraterrestre", "a friendly little alien"), new Word("🐰", "un lapin", "a cute bunny"),
        new Word("🦊", "un renard", "a cute fox"), new Word("🐼", "un panda", "a cute panda"),
        new Word("🦁", "un lion", "a friendly lion"), new Word("🐧", "un pingouin", "a cute penguin"),
        new Word("🐙", "une pieuvre", "a smiling octopus"), new Word("🐸", "une grenouille", "a smiling frog"),
        new Word("🐻", "un ours", "a cute teddy bear"), new Word("🐘", "un éléphant", "a cute baby elephant"),
        new Word("🦉", "un hibou", "a cute owl"), new Word("🐢", "une tortue", "a cute turtle"),
        new Word("🐵", "un singe", "a playful monkey"), new Word("🦈", "un requin", "a friendly smiling shark"),
        new Word("🐴", "un poney", "a cute pony"), new Word("🐭", "une souris", "a cute mouse"),
        new Word("👻", "un fantôme", "a cute smiling ghost"), new Word("⛄", "un bonhomme de neige", "a cheerful snowman"),
    };

    public static final Word[] HOW = {
        new Word("☠", "en pirate", "dressed as a pirate with a pirate hat"),
        new Word("🚀", "en astronaute", "wearing an astronaut suit"),
        new Word("🛡", "en chevalier", "dressed as a knight in armor"),
        new Word("👑", "en roi", "wearing a royal crown and a cape"),
        new Word("🎩", "en magicien", "dressed as a magician with a top hat"),
        new Word("🦸", "en super-héros", "dressed as a superhero with a cape"),
        new Word("🍳", "en cuisinier", "dressed as a chef with a chef hat"),
        new Word("🔍", "en détective", "dressed as a detective with a magnifying glass"),
        new Word("🚒", "en pompier", "dressed as a firefighter with a helmet"),
        new Word("🤡", "en clown", "dressed as a cheerful circus clown"),
        new Word("🎅", "en Père Noël", "dressed as Santa Claus"),
        new Word("⚽", "qui joue au foot", "playing football"),
        new Word("🎵", "qui danse", "dancing happily"),
        new Word("😴", "qui dort", "sleeping peacefully"),
        new Word("😂", "qui rit", "laughing out loud"),
    };

    public static final Word[] WHERE = {
        new Word("🌙", "sur la lune", "standing on the moon, stars behind"),
        new Word("🪐", "dans l'espace", "floating in space among planets"),
        new Word("🏰", "devant un château", "in front of a fairy tale castle"),
        new Word("🌊", "sous la mer", "under the sea among bubbles and seaweed"),
        new Word("🌳", "dans la forêt", "in a forest with big trees"),
        new Word("🏝", "sur une île", "on a small desert island with a palm tree"),
        new Word("☁", "dans les nuages", "sitting on fluffy clouds"),
        new Word("🌈", "sous un arc-en-ciel", "under a big rainbow"),
        new Word("🎪", "au cirque", "in front of a circus tent"),
        new Word("❄", "dans la neige", "in the snow with snowflakes"),
        new Word("🌋", "près d'un volcan", "near a volcano"),
        new Word("🌷", "dans un jardin", "in a garden full of flowers"),
        new Word("🏫", "à l'école", "at school in front of a blackboard"),
        new Word("🏙", "dans la ville", "in a city with tall buildings"),
    };

    public static final Word[] WITH = {
        new Word("🎂", "un gâteau", "a big birthday cake"), new Word("🎈", "un ballon", "a balloon"),
        new Word("🎁", "un cadeau", "a gift box"), new Word("🍦", "une glace", "an ice cream cone"),
        new Word("🎸", "une guitare", "a guitar"), new Word("🪄", "une baguette magique", "a magic wand"),
        new Word("💰", "un trésor", "a treasure chest"), new Word("📖", "un livre", "an open book"),
        new Word("🛹", "un skateboard", "a skateboard"), new Word("🚲", "un vélo", "a bicycle"),
        new Word("☂", "un parapluie", "an umbrella"), new Word("🌟", "des étoiles", "stars"),
        new Word("🌼", "des fleurs", "flowers"), new Word("🍕", "une pizza", "a pizza"),
        new Word("💖", "des cœurs", "hearts"), new Word("🔭", "un télescope", "a telescope"),
    };

    /** Diplômes : icône et titre. */
    public static final Drawing[] DIPLOMAS = make("📚 Super lecteur", "🧮 As du calcul", "🧹 Champion du rangement",
            "🤝 Meilleur copain", "🎨 Grand artiste", "🏆 Champion de sport", "🍳 Petit chef", "🦷 Dents bien brossées",
            "💪 Courage extraordinaire", "😴 Roi du dodo");

    /** Labyrinthes : le départ, l'arrivée, puis la consigne. */
    public static final String[][] MAZES = {
        {"🐭", "🧀", "Aide la souris à trouver le fromage"},
        {"🐝", "🌻", "Aide l'abeille à trouver la fleur"},
        {"🐶", "🦴", "Aide le chien à trouver son os"},
        {"🚀", "🪐", "Aide la fusée à rejoindre Saturne"},
        {"🐰", "🥕", "Aide le lapin à trouver la carotte"},
        {"🧭", "💰", "Trouve le chemin du trésor"},
    };

    /** Icônes des écrans et des modèles générés. */
    public static final String WORKSHOP = "🎨", GALLERY = "🖼", MANDALA = "🌼", MAZE = "🧀", GAMES = "🎲", NAME = "🏷",
            DIPLOMA = "🏆", BOOKMARK = "📖", DOOR = "🚪", NOTEBOOK = "📒", SEARCH = "🔍", MEMORY = "🧠", STAR = "🌟";

    /** Phrase lue par l'enfant : « Un dragon et un chat en pirate, sur la lune, avec un gâteau ». */
    public static String sentence(Context c, List<Word> who, Word how, Word where, List<Word> with) {
        String s = join(c, who, how, where, with);
        return s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1);
    }

    /** La même phrase en anglais, plus détaillée, pour le dessinateur du serveur. */
    public static String request(List<Word> who, Word how, Word where, List<Word> with) {
        return join(null, who, how, where, with);
    }

    /** Sans contexte, donne la phrase destinée au dessinateur. */
    private static String join(Context c, List<Word> who, Word how, Word where, List<Word> with) {
        StringBuilder s = new StringBuilder(list(c, who));
        if (how != null) s.append(' ').append(word(c, how));
        if (where != null) s.append(", ").append(word(c, where));
        if (!with.isEmpty()) s.append(c == null ? ", with " : c.getString(R.string.word_with)).append(list(c, with));
        return s.toString();
    }

    private static String list(Context c, List<Word> words) {
        StringBuilder s = new StringBuilder();
        for (Word w : words) {
            if (s.length() > 0) s.append(c == null ? " and " : c.getString(R.string.word_and));
            s.append(word(c, w));
        }
        return s.toString();
    }

    private static String word(Context c, Word w) { return c == null ? w.english : Names.of(c, w.french); }

    private static Drawing[] make(String... specs) {
        Drawing[] d = new Drawing[specs.length];
        for (int i = 0; i < specs.length; i++) d[i] = new Drawing(specs[i]);
        return d;
    }
}
