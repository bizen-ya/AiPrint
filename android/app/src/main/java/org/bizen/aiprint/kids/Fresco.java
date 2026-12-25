package org.bizen.aiprint.kids;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RectF;
import android.graphics.Typeface;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import org.bizen.aiprint.R;
import org.bizen.aiprint.doc.BlockRenderer;
import org.bizen.aiprint.printer.MonoImage;

/**
 * Une longue frise à colorier et à compléter, inventée à partir d'un ou deux mondes. Le paysage, les personnages
 * et les endroits laissés à l'enfant changent à chaque tirage. Dessinée en largeur, imprimée sur la longueur du rouleau.
 */
public final class Fresco {
    private static final int MEADOW = 0, SEA = 1, SPACE = 2, SNOW = 3, SAND = 4, CITY = 5;

    /** Un mot à choisir et ce qu'il apporte à la frise. */
    public static final class World {
        public final String icon, name;
        /** Ce que l'on demande au serveur de dessiner. */
        final String english;
        final int ground;
        /** Personnages, éléments du décor, objets du ciel et petits détails du sol. */
        final String[] heroes, scenery, sky, small;

        World(String icon, String name, String english, int ground, String heroes, String scenery, String sky, String small) {
            this.icon = icon;
            this.name = name;
            this.english = english;
            this.ground = ground;
            this.heroes = heroes.split(" ");
            this.scenery = scenery.split(" ");
            this.sky = sky.split(" ");
            this.small = small.split(" ");
        }
    }

    public static final World[] WORLDS = {
        new World("🐉", "les dragons", "friendly little dragons, a wizard and a princess, with castles and a volcano",
                MEADOW, "🐉 🧙 🐎 🤴 👸 🐲", "🏰 🌳 🌋 🌲", "🦇 🐉 🦅", "🛡 👑 🍄 💎"),
        new World("🚀", "l'espace", "cute aliens, friendly robots and an astronaut, with rockets and ringed planets",
                SPACE, "👽 🤖 🚀 👾 🛸", "🚀 🔭 🛰 🏠", "🪐 🌍 🛸 🌠 🛰 🌙", "🌟 💎 🌟"),
        new World("🦖", "les dinosaures", "friendly little dinosaurs, with palm trees and a volcano",
                MEADOW, "🦖 🦕 🦣 🐊 🦎", "🌋 🌴 🌳", "🌞 🦅", "🥚 🦴 🌿 🐾"),
        new World("🐠", "la mer", "smiling dolphins, turtles, fish, an octopus and a mermaid under the sea, with corals and seaweed",
                SEA, "🐬 🐳 🦈 🐙 🐠 🐢 🦑 🧜", "⛵ 🚢 ⛵", "🐠 🐟 🐡", "🦀 🐚 🦞 ⚓"),
        new World("🦜", "les pirates", "cheerful children dressed as pirates, a parrot and a monkey, with a sailing ship, palm trees and a treasure chest",
                SAND, "🦜 🐒 🐊 🐢 🐙", "🏝 🌴 ⛵ 🌴", "🌞 🦜 🕊", "💰 ⚓ 🗝 🦀 🐚"),
        new World("🦄", "les licornes", "cute unicorns, fairies and a princess, with a castle, rainbows and big flowers",
                MEADOW, "🦄 🧚 👸 🐎 🦢", "🏰 🌳 🌈", "🦋 🌈 🌟", "🌸 🍄 💖 💎"),
        new World("🦁", "la savane", "friendly lions, elephants, giraffes, zebras and monkeys, with savanna trees",
                MEADOW, "🦁 🐘 🦒 🐆 🦓 🦏 🐒", "🌴 🌳 🌵", "🌞 🦅 🦜", "🐍 🌿 🐾"),
        new World("🦊", "la forêt", "cute foxes, bears, rabbits, deer, owls and hedgehogs, with trees and big mushrooms",
                MEADOW, "🦊 🐻 🦌 🦉 🦔 🐿 🐰", "🌲 🌳 🏡 🌲", "🦋 🐝 🦅", "🍄 🐌 🌿 🐞"),
        new World("🐮", "la ferme", "cute cows, pigs, sheep, hens and a horse, with a barn, a tractor and sunflowers",
                MEADOW, "🐄 🐖 🐑 🐓 🐎 🐕 🐐", "🚜 🏡 🌳", "🌞 🦋 🐝", "🌻 🐣 🐤 🥕"),
        new World("🐧", "la neige", "cute penguins, snowmen, seals and a reindeer, with fir trees and snowy cabins",
                SNOW, "🐧 ⛄ 🦌 🐻 🦭 🛷", "🎄 🌲 🏡 🌲", "❄ 🌙 ❄", "❄ 🎿 🎁"),
        new World("🎅", "Noël", "Santa Claus, reindeer, snowmen and elves, with Christmas trees and big presents",
                SNOW, "🎅 ⛄ 🦌 🐧 🛷", "🎄 🏡 🎄", "🔔 🌟 ❄", "🎁 🧸 🍭 🔔"),
        new World("👻", "les fantômes", "a little vampire boy with a cape, cute smiling ghosts, a cat and an owl, with a funny castle and pumpkins",
                MEADOW, "👻 🧛 🧟 🐈 🦉", "🏰 🌳 🏚", "🌙 🦇 👻", "🎃 🕷 🍬 🕸"),
        new World("🤖", "les robots", "funny friendly toy robots of different shapes, with a city, gears and flying saucers",
                CITY, "🤖 👾 🤖 🦾", "🏢 🏠 🗼", "🛸 🚁 🛰", "🔋 🔧 ⚙ 💡"),
        new World("🚗", "la ville", "smiling cars, a fire truck, a bus, bicycles and dogs, with houses, shops and trees",
                CITY, "🚗 🚒 🚓 🚌 🚲 🚜 🏎", "🏢 🏠 🏬 🏡", "✈ 🚁 🎈", "🚦 🌷 🐕 🐈"),
        new World("🎪", "le cirque", "clowns, jugglers, acrobats, a circus elephant and a lion, with circus tents and balloons",
                MEADOW, "🤡 🤹 🐘 🦁 🐒 🤸", "🎪 🎡 🎠", "🎈 🎉 🎈", "🎩 🥁 🎺 🍿"),
        new World("🍭", "les gourmandises", "smiling cupcakes, donuts, cookies and ice creams with arms and legs, with lollipop trees and candy hills",
                MEADOW, "🧁 🍩 🍪 🍦 🎂 🍓", "🍭 🎂 🍦 🍭", "🍬 🍩 🎈", "🍒 🍓 🍬 🍫"),
        new World("⚽", "le sport", "cheerful children playing football, cycling, running and doing gymnastics, with trees and goals",
                MEADOW, "⛹ 🚴 🤸 🏇 🏃 🤾", "🥅 🌳 🏆", "🎈 🌞 🏐", "⚽ 🏀 🎾 🏉"),
        new World("🏖", "la plage", "cheerful children in T-shirts building sandcastles, crabs, turtles and seals, with palm trees, parasols and sailing boats",
                SAND, "🏄 🐢 🦀 🏊 🦭 🐕", "🌴 ⛱ ⛵", "🌞 🪁 🕊", "🐚 🍦 🍉 🦀"),
    };

    /** Icônes qui ne montrent qu'une tête : la frise leur dessine un corps. */
    private static final String HEADS = "👽 🤖 👸 🤴 🧙 🧟 🧛 🦁 🦊 🐻 🐰 🤡 🎅";

    private static final int H = 576, SLOT = 400, HEAD = 330;
    /** Tranches d'âge : 3 à 5 ans, 6 à 8 ans, 9 à 12 ans. */
    public static final int YOUNG = 0, MIDDLE = 1, OLD = 2;
    /** Ce qui sort vraiment du papier : la frise tient entre ces deux lignes. */
    private static final float TOP = 10, BOTTOM = H - 10;

    private final Context context;
    private final Typeface font;
    private final Random r;
    private final World[] order;
    private final List<World> chosen;
    private final int length, slots, age;
    private final float phase;
    private final Bitmap bitmap;
    private final Canvas c;
    /** Derniers dessins posés, pour varier. */
    private final List<String> recent = new ArrayList<>();
    /** Petits dessins posés, à retrouver par les grands. */
    private final java.util.Set<String> hidden = new java.util.LinkedHashSet<>();

    /** Frise couchée, telle qu'on la regarde. {@code slots} : nombre de scènes. */
    public static MonoImage draw(Context context, List<World> worlds, int slots, int age, String name, long seed, int width) {
        return new Fresco(context, worlds, slots, age, seed, width).draw(name);
    }

    /** Demande au serveur, faite seulement de nos propres mots. */
    public static String request(List<World> worlds) {
        return worlds.size() < 2 ? worlds.get(0).english
                : "on the left, " + worlds.get(0).english + "; on the right, " + worlds.get(1).english + "; in the middle, a happy child waves, with hills and stars behind";
    }

    /** Pour l'imprimante : la longueur de la frise suit celle du papier. */
    public static MonoImage turned(MonoImage flat) {
        MonoImage out = new MonoImage(flat.height, flat.width);
        for (int y = 0; y < flat.height; y++)
            for (int x = 0; x < flat.width; x++) if (flat.get(x, y)) out.set(flat.height - 1 - y, x);
        return out;
    }

    private Fresco(Context context, List<World> worlds, int slots, int age, long seed, int width) {
        this.age = age;
        this.context = context;
        this.slots = slots;
        chosen = worlds;
        r = new Random(seed);
        font = KidsArt.iconFont(context);
        phase = r.nextFloat() * 10;
        length = HEAD + slots * SLOT + (age == OLD ? 700 : 60);
        // Deux mondes : chacun sa moitié, dans un ordre tiré au sort, et des visiteurs de l'un chez l'autre.
        order = new World[slots];
        boolean swap = r.nextBoolean();
        for (int i = 0; i < slots; i++) {
            boolean second = i >= (slots + (swap ? 1 : 0)) / 2;
            order[i] = worlds.size() < 2 ? worlds.get(0) : worlds.get(second != swap ? 1 : 0);
        }
        float k = width / (float) H;
        bitmap = Bitmap.createBitmap(Math.round(length * k), width, Bitmap.Config.RGB_565);
        bitmap.eraseColor(Color.WHITE);
        c = new Canvas(bitmap);
        c.scale(k, k);
    }

    private <T> T pick(T[] from) { return from[r.nextInt(from.length)]; }

    private float between(float a, float b) { return a + r.nextFloat() * (b - a); }

    private World at(float x) { return order[Math.max(0, Math.min(slots - 1, (int) ((x - HEAD) / SLOT)))]; }

    /** Trait plus épais pour les petits, plus fin pour les grands. */
    private Paint line(float width) { return KidsArt.stroke(width * (age == YOUNG ? 1.6f : age == OLD ? 0.85f : 1)); }

    // ---- Paysage

    private static float base(World w) { return w.ground == SEA ? 520 : w.ground == CITY ? 470 : w.ground == SPACE ? 478 : 455; }

    /** Hauteur du sol. Une falaise sépare la mer de la terre, le reste ondule doucement. */
    private float ground(float x) {
        World here = at(x);
        float y = base(here);
        if (here.ground == MEADOW || here.ground == SNOW || here.ground == SAND)
            y += 14 * Math.sin(x / 95 + phase) + 7 * Math.sin(x / 41 + phase * 2);
        if (here.ground == SPACE || here.ground == SEA) y += 7 * Math.sin(x / 60 + phase);
        for (int i = 1; i < slots; i++) {
            World a = order[i - 1], b = order[i];
            if (a == b) continue;
            float edge = HEAD + i * SLOT, d = x - edge;
            if (Math.abs(d) > 110) continue;
            boolean sea = a.ground == SEA != (b.ground == SEA);
            float t = d / 110, mix = 0.5f + 0.5f * (float) Math.sin(t * Math.PI / 2);
            y = base(a) * (1 - mix) + base(b) * mix;
            if (sea) { // la falaise se dresse du côté de la terre
                float s = a.ground == SEA ? t : -t; // -1 en mer, 1 à terre
                y = s < -0.55f ? 520 : s < 0 ? 520 - (s + 0.55f) / 0.55f * 340 : 180 + s * 275;
            }
        }
        return y;
    }

    private static final float SURFACE = 190;

    private Path groundPath() {
        Path p = new Path();
        p.moveTo(-10, ground(0));
        for (float x = 0; x <= length + 10; x += 6) p.lineTo(x, ground(x));
        return p;
    }

    private void landscape() {
        // Collines ou montagnes au loin, une ligne plus fine.
        for (int i = 0; i < slots; i++) {
            World w = order[i];
            float x = HEAD + i * SLOT;
            if (w.ground == SEA) continue;
            if (w.ground == CITY) {
                float left = x + 10;
                while (left < x + SLOT - 40) {
                    float wide = age == YOUNG ? between(110, 150) : between(50, 90), top = between(230, 340);
                    if (left + wide > x + SLOT) break;
                    shape(rect(left, top, left + wide, 480), 3.5f);
                    if (age != YOUNG) for (float wy = top + 20; wy < 420; wy += 38)
                        for (float wx = left + 13; wx < left + wide - 18; wx += 26) c.drawRect(wx, wy, wx + 11, wy + 16, line(2.5f));
                    left += wide + between(0, 26);
                }
                continue;
            }
            int hills = age == YOUNG ? 1 : age == OLD ? 2 : 1 + r.nextInt(2);
            for (int n = 0; n < hills; n++) {
                float mid = x + between(80, SLOT - 80), half = between(110, 170), top = between(250, 340);
                Path p = new Path();
                p.moveTo(mid - half, 480);
                if (w.ground == SNOW || w.ground == SPACE && r.nextBoolean()) {
                    p.lineTo(mid, top);
                    p.lineTo(mid + half, 480);
                    shape(p, 3.5f);
                    Path cap = new Path();
                    float s = 0.32f, y = top + (480 - top) * s;
                    cap.moveTo(mid - half * s, y);
                    for (int z = 1; z <= 4; z++) cap.lineTo(mid - half * s + half * s * z / 2, y + (z % 2 == 1 ? 16 : z == 4 ? 0 : -6));
                    c.drawPath(cap, line(3.5f));
                } else {
                    p.cubicTo(mid - half * 0.5f, top - 20, mid + half * 0.5f, top - 20, mid + half, 480);
                    shape(p, 3.5f);
                }
            }
        }
        // Le sol cache le pied des collines.
        Path line = groundPath(), solid = new Path(line);
        solid.lineTo(length + 20, H + 20);
        solid.lineTo(-10, H + 20);
        solid.close();
        c.drawPath(solid, white());
        sea();
        c.drawPath(line, line(6));
        texture();
    }

    /** Vagues de la surface, là où le mot est la mer. */
    private void sea() {
        for (int row = 0; row < 2; row++) {
            boolean down = false;
            Path p = new Path();
            for (float x = 0; x < length; x += 4) {
                float edge = at(x).ground == SEA && ground(x) > SURFACE + 12 + row * 22 ? 1 : 0;
                float y = SURFACE + row * 22 + 9 * (float) Math.abs(Math.sin(x / 26 + row * 0.8f));
                if (edge == 0 || x > length - 4) down = false;
                else if (!down) {
                    p.moveTo(x, y);
                    down = true;
                } else p.lineTo(x, y);
            }
            c.drawPath(p, line(row == 0 ? 5 : 3));
        }
    }

    /** Petits traits qui disent de quoi le sol est fait. */
    private void texture() {
        Paint line = line(3.5f);
        for (float x = 16; x < length - 30; x += age == YOUNG ? between(110, 190) : between(26, 60)) {
            World w = at(x);
            float y = ground(x), room = BOTTOM - y;
            if (room < 26 || Math.abs(ground(x + 12) - y) > 14) continue;
            float d = y + between(16, Math.max(17, room - 8));
            switch (w.ground) {
                case SPACE: // cratères
                    float s = between(9, 24);
                    c.drawOval(new RectF(x, d - s * 0.35f, x + 2 * s, d + s * 0.35f), line);
                    break;
                case SAND:
                case SEA:
                    c.drawCircle(x, d, 2.6f, KidsArt.fill());
                    c.drawCircle(x + 13, d + 5, 2.2f, KidsArt.fill());
                    break;
                case CITY: // bandes de la route
                    c.drawLine(x, 528, x + 24, 528, line(5));
                    break;
                case SNOW:
                    c.drawArc(new RectF(x, d - 6, x + 30, d + 6), 190, 130, false, line);
                    break;
                default: // touffes d'herbe
                    c.drawLine(x - 6, d, x - 11, d - 10, line);
                    c.drawLine(x, d, x, d - 15, line);
                    c.drawLine(x + 6, d, x + 11, d - 10, line);
            }
        }
    }

    // ---- Formes

    private static Paint white() {
        Paint p = KidsArt.fill();
        p.setColor(Color.WHITE);
        return p;
    }

    private static Path rect(float l, float t, float right, float b) {
        Path p = new Path();
        p.addRect(l, t, right, b, Path.Direction.CW);
        return p;
    }

    /** Une forme à colorier : blanche dedans, elle cache ce qui est derrière. */
    private void shape(Path p, float line) {
        c.drawPath(p, white());
        c.drawPath(p, line(line));
    }

    /** Une icône posée sur le papier : son intérieur et un liseré restent blancs pour bien la détacher. */
    private void icon(String s, float cx, float bottom, float size, float angle, boolean mirror) {
        Path p = KidsArt.iconPath(font, s, new RectF(-size / 2, -size / 2, size / 2, size / 2));
        RectF b = new RectF();
        p.computeBounds(b, true);
        Matrix m = new Matrix();
        if (mirror) m.postScale(-1, 1);
        m.postRotate(angle);
        m.postTranslate(cx, bottom - b.bottom);
        p.transform(m);
        Path inside = new Path();
        PathMeasure contours = new PathMeasure(p, true);
        do {
            Path one = new Path();
            contours.getSegment(0, contours.getLength(), one, true);
            one.close();
            c.drawPath(one, white());
            inside.addPath(one);
        } while (contours.nextContour());
        Paint halo = KidsArt.stroke(11);
        halo.setColor(Color.WHITE);
        c.drawPath(inside, halo);
        c.drawPath(p, KidsArt.fill());
    }

    private void text(String s, float cx, float baseline, float size, float max, boolean bold) {
        Paint p = KidsArt.fill();
        p.setTypeface(Typeface.create(bold ? "sans-serif-black" : "sans-serif-medium", Typeface.NORMAL));
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(size);
        float w = p.measureText(s);
        if (w > max) p.setTextSize(size * max / w);
        c.drawText(s, cx, baseline, p);
    }

    private void cloud(float x, float y, float s) {
        Path p = new Path(), q = new Path();
        float[][] puffs = {{0, 0, 26}, {32, -16, 32}, {68, -6, 27}, {92, 6, 18}};
        for (float[] f : puffs) {
            q.reset();
            q.addCircle(x + f[0] * s, y + f[1] * s, f[2] * s, Path.Direction.CW);
            p.op(q, Path.Op.UNION);
        }
        p.op(rect(x - 5 * s, y, x + 96 * s, y + 23 * s), Path.Op.UNION);
        shape(p, 4);
    }

    // ---- Scènes

    private MonoImage draw(String name) {
        landscape();
        for (int i = 0; i < slots; i++) sky(i);
        // L'enfant complète une scène sur deux environ, jamais deux fois la même demande de suite.
        List<Integer> tasks = new ArrayList<>(Arrays.asList(0, 1, 2, 3));
        Collections.shuffle(tasks, r);
        int first = r.nextInt(2);
        for (int i = 0; i < slots; i++) scenery(i, i % 2 == first);
        for (int i = 0; i < slots; i++) scene(i, i % 2 == first ? tasks.get(i / 2 % 4) : age == OLD && i % 3 == 0 ? tasks.get((i / 2 + 2) % 4) : -1);
        if (age == OLD) quests();
        title(name);
        return BlockRenderer.inkFromText(bitmap);
    }

    /** Un monde de la frise, ou l'autre : c'est là que les deux mots se rencontrent. */
    private World guest(World here, float chance) {
        return chosen.size() > 1 && r.nextFloat() < chance ? chosen.get(chosen.get(0) == here ? 1 : 0) : here;
    }

    /** Évite de reprendre un des derniers dessins posés. */
    private String fresh(String[] from) {
        String s = pick(from);
        for (int i = 0; i < 12 && recent.contains(s); i++) s = pick(from);
        recent.add(s);
        if (recent.size() > 7) recent.remove(0);
        return s;
    }

    private void sky(int i) {
        World w = order[i];
        float x = HEAD + i * SLOT;
        if (w.ground == SEA) { // au-dessus de l'eau, puis entre deux eaux
            if (r.nextBoolean()) cloud(x + between(40, 260), between(56, 80), between(0.7f, 1));
            for (int n = 0; n < (age == YOUNG ? 0 : 2); n++) icon(pick(w.sky), x + between(40, SLOT - 40), between(290, 340), between(50, 70), 0, r.nextBoolean());
            for (int n = 0; n < (age == YOUNG ? 3 : 7); n++) c.drawCircle(x + between(10, SLOT - 10), between(250, 470), age == YOUNG ? between(12, 20) : between(4, 11), line(3));
            return;
        }
        if (w.ground == SPACE || w.ground == SNOW)
            for (int n = 0; n < (age == YOUNG ? 4 : 12); n++) {
                float sx = x + between(8, SLOT - 8), sy = between(TOP + 10, 250), s = age == YOUNG ? between(12, 17) : between(4, 9);
                for (int a = 0; a < 2; a++) c.drawLine(sx - (a == 0 ? s : 0), sy - (a == 0 ? 0 : s), sx + (a == 0 ? s : 0), sy + (a == 0 ? 0 : s), line(3));
            }
        else if (age != YOUNG && r.nextInt(4) > 0) cloud(x + between(10, 100), between(62, 100), between(0.8f, 1.2f));
        if (age == YOUNG) { // une seule chose dans le ciel, bien grande
            if (i % 2 == 0) cloud(x + between(90, 170), between(72, 90), 1.4f);
            else icon(fresh(w.sky), x + between(150, 250), between(140, 155), 125, 0, false);
            return;
        }
        if (age == OLD) icon(fresh(w.sky), x + between(120, 180), between(190, 225), between(55, 75), between(-12, 12), r.nextBoolean());
        icon(fresh(guest(w, 0.4f).sky), x + between(230, SLOT - 60), between(125, 165), between(80, 112), between(-12, 12), r.nextBoolean());
    }

    /** {@code left} : laisse la droite libre pour ce que l'enfant doit compléter. */
    private void scenery(int i, boolean left) {
        World w = order[i];
        float x = HEAD + i * SLOT;
        if (age == YOUNG) return; // les petits n'ont que de grands personnages
        if (w.ground == SEA) {
            float at = x + between(140, SLOT - 140);
            icon(pick(w.scenery), at, SURFACE + 14, between(120, 150), 0, false);
            for (int n = 0; n < 3; n++) weed(x + between(30, SLOT - 30));
            return;
        }
        left |= r.nextBoolean();
        float at = x + (left ? between(80, 110) : between(SLOT - 110, SLOT - 80));
        World from = guest(w, 0.25f);
        icon(fresh((from.ground == SEA ? w : from).scenery), at, ground(at) + 8, between(190, 240), 0, false);
        if (age == OLD) icon(fresh(w.scenery), x + (left ? between(280, 330) : between(60, 110)), ground(at) - 6, between(110, 140), 0, false);
    }

    private void weed(float x) {
        if (at(x).ground != SEA || ground(x) < 480) return;
        Path p = new Path();
        float y = ground(x), tall = between(60, 130);
        p.moveTo(x - 7, y);
        p.cubicTo(x - 32, y - tall * 0.4f, x + 22, y - tall * 0.7f, x, y - tall);
        p.cubicTo(x + 38, y - tall * 0.6f, x - 14, y - tall * 0.35f, x + 9, y);
        shape(p, 4);
    }

    /** task : -1 pour une scène toute faite, sinon ce que l'enfant doit inventer. */
    private void scene(int i, int task) {
        if (age == YOUNG) {
            bigScene(i, task);
            return;
        }
        World w = order[i];
        float x = HEAD + i * SLOT, mid = x + SLOT / 2f + between(-20, 20) - (task == 1 || task == 3 ? 24 : 0);
        World who = guest(w, 0.45f);
        String hero = fresh(who.heroes);
        boolean sea = w.ground == SEA;
        float size = age == OLD ? between(155, 185) : between(185, 225), foot = sea ? between(430, 470) : ground(mid) + between(18, 36);
        if (sea) size *= 0.85f;
        if (task == 1) { // corps sans tête
            float feet = sea ? 505 : Math.min(BOTTOM - 4, ground(mid) + 40);
            body(mid, feet, null);
            hint(1, x + SLOT - 92, feet - 8);
        } else if (task == 2) { // ami à inventer
            float feet = sea ? 505 : Math.min(BOTTOM - 4, ground(mid) + 40);
            Paint dash = line(4);
            dash.setPathEffect(new DashPathEffect(new float[]{13, 12}, 0));
            RectF box = new RectF(mid - 95, feet - 215, mid + 95, feet);
            c.drawRoundRect(box, 34, 34, white());
            c.drawRoundRect(box, 34, 34, dash);
            hint(0, mid, feet - 100);
        } else {
            if (HEADS.contains(hero)) body(mid, sea ? 505 : Math.min(BOTTOM - 4, ground(mid) + 40), hero);
            else icon(hero, mid, Math.min(BOTTOM - 2, foot), size, 0, r.nextBoolean());
            if (task == 0 && !sea) bubble(mid + (HEADS.contains(hero) ? 78 : size * 0.4f), HEADS.contains(hero) ? foot - 200 : foot - size + 10);
            else if (task >= 0) flag(x + SLOT - 72, sea ? 515 : Math.min(BOTTOM - 4, ground(x + SLOT - 80) + 34));
        }
        // Un compagnon ou un petit trésor au premier plan.
        float px = x + between(24, 70), py = Math.min(BOTTOM - 2, ground(px) + between(36, 60));
        if (Math.abs(ground(px + 30) - ground(px)) < 30) small(guest(w, 0.35f), px, py);
        if (age == OLD) for (int n = 0; n < 2; n++) {
            px = x + (n == 0 ? between(105, 135) : between(SLOT - 160, SLOT - 130));
            if (Math.abs(ground(px + 30) - ground(px)) < 30) small(w, px, BOTTOM - between(0, 10));
        }
        if (task < 0) {
            px = x + SLOT - between(40, 80);
            py = Math.min(BOTTOM - 2, ground(px) + between(36, 60));
            if (Math.abs(ground(px + 30) - ground(px)) < 30)
                icon(fresh((sea ? w : guest(w, 0.35f)).heroes), px, py, between(100, 125), 0, r.nextBoolean());
        }
    }

    private void small(World w, float x, float y) {
        String s = fresh(w.small);
        hidden.add(s);
        icon(s, x, y, age == OLD ? between(48, 66) : between(64, 88), 0, r.nextBoolean());
    }

    /** Pour les petits : un seul grand personnage par scène, et rien à lire. */
    private void bigScene(int i, int task) {
        World w = order[i];
        float mid = HEAD + (i + 0.5f) * SLOT, feet = w.ground == SEA ? 510 : Math.min(BOTTOM - 4, ground(mid) + 44);
        String hero = task == 1 ? null : fresh(w.heroes);
        if (hero != null && !HEADS.contains(hero)) {
            icon(hero, mid, feet - (w.ground == SEA ? 20 : 0), 300, 0, r.nextBoolean());
            return;
        }
        c.save();
        c.scale(1.2f, 1.2f, mid, feet);
        body(mid, feet, hero);
        c.restore();
    }

    /** Pour les grands : des dessins à retrouver, et une histoire à finir. */
    private void quests() {
        float x = HEAD + slots * SLOT + 20;
        String[] texts = {context.getString(R.string.page_fresco_count), context.getString(R.string.page_fresco_story)};
        for (int n = 0; n < 2; n++) {
            float left = n == 0 ? x : x + 260, right = n == 0 ? x + 235 : x + 660;
            Path board = new Path();
            board.addRoundRect(new RectF(left, 34, right, BOTTOM - 24), 24, 24, Path.Direction.CW);
            shape(board, 6);
            text(texts[n], (left + right) / 2, 84, 32, right - left - 30, true);
        }
        Paint dash = KidsArt.stroke(3);
        dash.setPathEffect(new DashPathEffect(new float[]{10, 9}, 0));
        int n = 0;
        for (String s : hidden) {
            if (n == 4) break;
            icon(s, x + 62, 184 + 104 * n, 78, 0, false);
            text("=", x + 128, 160 + 104 * n, 40, 40, true);
            c.drawLine(x + 152, 166 + 104 * n, x + 214, 166 + 104 * n++, dash);
        }
        for (float y = 156; y < BOTTOM - 50; y += 58) c.drawLine(x + 284, y, x + 636, y, dash);
    }

    private String hintText(int which) { return context.getResources().getStringArray(R.array.page_fresco)[which]; }

    /** Consigne sur une ou deux lignes, sur une petite pancarte ou dans le cadre. */
    private void hint(int which, float cx, float cy) {
        String[] words = hintText(which).split(" ");
        List<String> lines = new ArrayList<>();
        StringBuilder s = new StringBuilder();
        for (String w : words) {
            if (s.length() > 0 && s.length() + w.length() > 10) {
                lines.add(s.toString());
                s.setLength(0);
            }
            s.append(s.length() > 0 ? " " : "").append(w);
        }
        lines.add(s.toString());
        float top = which == 0 ? cy - 16 * (lines.size() - 1) + 9 : cy - 62 - 32 * lines.size();
        if (which != 0) { // pancarte plantée dans le sol
            shape(rect(cx - 6, top + 30 * lines.size() - 14, cx + 6, cy), 4);
            Path board = new Path();
            board.addRoundRect(new RectF(cx - 74, top - 34, cx + 74, top + 32 * lines.size() - 18), 12, 12, Path.Direction.CW);
            shape(board, 5);
        }
        for (int n = 0; n < lines.size(); n++) text(lines.get(n), cx, top + 32 * n, 27, which == 0 ? 170 : 132, true);
    }

    /** Un personnage debout ; sans {@code head}, la tête reste à dessiner. */
    private void body(float cx, float feet, String head) {
        boolean robe = r.nextBoolean();
        Path legs = new Path(), arms = new Path(), chest = new Path();
        for (int s = -1; s < 2; s += 2) {
            legs.addRoundRect(new RectF(cx + s * 24 - 14, feet - 70, cx + s * 24 + 14, feet - 8), 10, 10, Path.Direction.CW);
            legs.addRoundRect(new RectF(cx + s * 30 - 24, feet - 20, cx + s * 30 + 24, feet), 10, 10, Path.Direction.CW);
            Path arm = new Path();
            arm.moveTo(cx + s * 34, feet - 142);
            boolean up = r.nextBoolean();
            arm.quadTo(cx + s * 78, feet - (up ? 150 : 128), cx + s * 84, feet - (up ? 196 : 82));
            Paint thick = KidsArt.stroke(26), inner = KidsArt.stroke(16);
            inner.setColor(Color.WHITE);
            c.drawPath(arm, thick);
            c.drawPath(arm, inner);
            Path hand = new Path();
            hand.addCircle(cx + s * 84, feet - (up ? 200 : 78), 16, Path.Direction.CW);
            shape(hand, 5);
        }
        shape(legs, 5);
        if (robe) {
            chest.moveTo(cx - 32, feet - 158);
            chest.lineTo(cx + 32, feet - 158);
            chest.lineTo(cx + 66, feet - 44);
            chest.quadTo(cx, feet - 26, cx - 66, feet - 44);
            chest.close();
        } else chest.addRoundRect(new RectF(cx - 46, feet - 160, cx + 46, feet - 52), 24, 24, Path.Direction.CW);
        shape(chest, 5);
        for (int n = 0; n < 3; n++) c.drawCircle(cx, feet - 134 + 27 * n, 5, KidsArt.fill());
        if (head != null) {
            icon(head, cx, feet - 146, 142, 0, false);
            return;
        }
        Paint dash = line(4);
        dash.setPathEffect(new DashPathEffect(new float[]{12, 11}, 0));
        RectF round = new RectF(cx - 56, feet - 278, cx + 56, feet - 164);
        c.drawOval(round, white());
        c.drawOval(round, dash);
    }

    /** Bulle vide : à l'enfant d'écrire ou de dessiner ce que pense le personnage. */
    private void bubble(float x, float y) {
        y = Math.max(TOP + 108, y);
        float left = x - 10;
        Path p = new Path(), tail = new Path();
        p.addOval(new RectF(left, y - 100, left + 178, y + 8), Path.Direction.CW);
        tail.moveTo(left + 28, y - 26);
        tail.lineTo(left - 8, y + 36);
        tail.lineTo(left + 66, y - 6);
        tail.close();
        p.op(tail, Path.Op.UNION);
        shape(p, 5);
    }

    /** Drapeau blanc à décorer. */
    private void flag(float x, float foot) {
        shape(rect(x - 60, foot - 250, x - 52, foot), 4);
        Path p = new Path();
        p.moveTo(x - 52, foot - 246);
        p.cubicTo(x - 10, foot - 270, x + 20, foot - 222, x + 66, foot - 246);
        p.lineTo(x + 66, foot - 146);
        p.cubicTo(x + 20, foot - 122, x - 10, foot - 170, x - 52, foot - 146);
        p.close();
        shape(p, 5);
        Path board = new Path();
        board.addRoundRect(new RectF(x - 74, foot - 112, x + 62, foot - 70), 10, 10, Path.Direction.CW);
        shape(board, 4);
        text(hintText(2), x - 6, foot - 82, 25, 120, true);
    }

    private void title(String name) {
        Path board = new Path();
        board.addRoundRect(new RectF(16, 150, 296, 356), 26, 26, Path.Direction.CW);
        shape(rect(58, 340, 74, ground(66) + 30), 5);
        shape(rect(238, 340, 254, ground(246) + 30), 5);
        shape(board, 7);
        text(context.getString(name.isEmpty() ? R.string.page_fresco_mine : R.string.page_fresco_of), 156, 205, 36, 250, false);
        if (name.isEmpty()) {
            Paint dash = line(3);
            dash.setPathEffect(new DashPathEffect(new float[]{10, 9}, 0));
            c.drawLine(44, 262, 268, 262, dash);
        } else text(name, 156, 262, 58, 250, true);
        for (int i = 0; i < chosen.size(); i++) icon(chosen.get(i).icon, chosen.size() == 1 ? 156 : 112 + 88 * i, 346, 70, 0, false);
        cloud(70, 78, 1.1f);
    }
}
