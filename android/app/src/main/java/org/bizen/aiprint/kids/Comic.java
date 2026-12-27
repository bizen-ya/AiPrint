package org.bizen.aiprint.kids;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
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
 * La fresque des 9 à 12 ans : une bande dessinée d'aventure à finir. Des cases penchées, des plans de cinéma, des ombres,
 * des bulles et des légendes à écrire, et des cases laissées à dessiner.
 */
final class Comic {
    private static final int H = 576, HEAD = 330, SLOT = 400;
    private static final float TOP = 12, BOTTOM = H - 12, GAP = 7;
    private static final int WIDE = 0, CLOSE = 1, ACTION = 2, SHADOW = 3, BLANK = 4;

    /** Visages trop bébé pour un gros plan. */
    private static final String SMILES = "👸 🤴 🧙 🎅 🤡 🧚 👻 🐢";

    private final Context context;
    private final Typeface font;
    private final Random r;
    private final List<Fresco.World> worlds;
    private final int slots;
    private final Bitmap bitmap;
    private final Canvas c;
    private final List<String> recent = new ArrayList<>();
    private final List<Integer> shots = new ArrayList<>();
    private final List<String> captions, sounds;

    Comic(Context context, List<Fresco.World> worlds, int slots, long seed, int width) {
        this.context = context;
        this.worlds = worlds;
        this.slots = slots;
        r = new Random(seed);
        font = KidsArt.iconFont(context);
        captions = shuffled(R.array.page_comic_captions);
        sounds = shuffled(R.array.page_comic_sounds);
        float k = width / (float) H;
        bitmap = Bitmap.createBitmap(Math.round((HEAD + slots * SLOT + 20) * k), width, Bitmap.Config.RGB_565);
        bitmap.eraseColor(Color.WHITE);
        c = new Canvas(bitmap);
        c.scale(k, k);
    }

    private List<String> shuffled(int array) {
        List<String> all = new ArrayList<>(Arrays.asList(context.getResources().getStringArray(array)));
        Collections.shuffle(all, r);
        return all;
    }

    private static String next(List<String> from) {
        from.add(from.remove(0));
        return from.get(from.size() - 1);
    }

    private float between(float a, float b) { return a + r.nextFloat() * (b - a); }

    MonoImage draw(String name) {
        float[] edges = new float[slots + 1], slant = new float[slots + 1];
        for (int i = 0; i <= slots; i++) {
            boolean end = i == slots;
            edges[i] = HEAD + i * SLOT + (i == 0 || end ? 0 : between(-65, 65));
            slant[i] = end ? 0 : between(16, 44) * (r.nextBoolean() ? 1 : -1);
        }
        title(name, edges[0], slant[0]);
        int split = r.nextInt(3);
        for (int i = 0; i < slots; i++) {
            boolean last = i == slots - 1;
            // Une colonne sur trois est coupée en deux cases, l'une au-dessus de l'autre.
            float cut = i % 3 == split && !last ? between(255, 320) : BOTTOM, tilt = cut == BOTTOM ? 0 : between(-26, 26);
            for (int half = 0; half < (cut == BOTTOM ? 1 : 2); half++) {
                Path frame = new Path();
                float top = half == 0 ? TOP : cut + GAP, bottom = half == 0 && cut != BOTTOM ? cut - GAP : BOTTOM;
                float lean = half == 0 ? 0 : tilt, base = half == 0 ? tilt : 0;
                float a = side(edges[i], slant[i], top) + GAP, b = side(edges[i + 1], slant[i + 1], top) - GAP;
                float d = side(edges[i], slant[i], bottom) + GAP, e = side(edges[i + 1], slant[i + 1], bottom) - GAP;
                frame.moveTo(a, top + lean);
                frame.lineTo(b, top - lean);
                frame.lineTo(e, bottom - base);
                frame.lineTo(d, bottom + base);
                frame.close();
                RectF safe = new RectF(Math.max(a, d), top + Math.abs(lean), Math.min(b, e), bottom - Math.abs(base));
                panel(frame, safe, world(i), last ? BLANK : shot(), last);
            }
        }
        return BlockRenderer.inkFromText(bitmap);
    }

    private static float side(float x, float slant, float y) { return x + slant * (1 - 2 * y / H); }

    /** Les deux mondes alternent d'une case à l'autre. */
    private Fresco.World world(int i) { return worlds.get(i % worlds.size()); }

    /** Tous les plans passent avant qu'un même plan revienne. */
    private int shot() {
        if (shots.isEmpty()) {
            shots.addAll(Arrays.asList(WIDE, CLOSE, ACTION, SHADOW, BLANK));
            Collections.shuffle(shots, r);
        }
        return shots.remove(0);
    }

    /** {@code box} : la partie droite de la case, où rien n'est coupé. */
    private void panel(Path frame, RectF box, Fresco.World w, int shot, boolean last) {
        c.save();
        c.clipPath(frame);
        float cx = box.centerX(), h = box.height(), floor = box.bottom - h * 0.16f;
        boolean flip = r.nextBoolean();
        switch (shot) {
            case WIDE: { // un décor immense, un héros tout petit, en ombre
                backdrop(w, box, floor);
                float size = Math.min(h * 0.72f, box.width() * 0.68f), at = flip ? box.left + size * 0.5f + 8 : box.right - size * 0.5f - 8;
                place(fresh(w.scenery), at, floor + 12, size, 0, false, false);
                place(moving(w), flip ? box.right - 62 : box.left + 62, floor + h * 0.09f, h * 0.24f, 0, flip, true);
                break;
            }
            case CLOSE: { // gros plan, le personnage déborde de la case
                float size = Math.min(h * 0.92f, box.width() * 1.02f);
                rays(cx, box.bottom - size * 0.42f, Math.max(box.width(), h) * 1.3f, size * 0.56f);
                place(fresh(only(w, SMILES)), cx + (flip ? 24 : -24), box.bottom + size * 0.06f, size, 0, flip, false);
                break;
            }
            case ACTION: {
                speed(box);
                float size = Math.min(h * 0.62f, box.width() * 0.66f), at = cx + (flip ? 34 : -34);
                place(moving(w), at, box.centerY() + size * 0.58f, size, between(8, 18) * (flip ? 1 : -1), flip, false);
                burst(flip ? box.left + 84 : box.right - 84, box.bottom - Math.min(66, h * 0.25f), next(sounds));
                break;
            }
            case SHADOW: { // une silhouette devant la lune
                hatching(box);
                float moon = Math.min(h * 0.40f, box.width() * 0.40f);
                Path disc = new Path();
                disc.addCircle(cx, box.centerY() - h * 0.02f, moon, Path.Direction.CW);
                shape(disc, 5);
                c.drawPath(ridge(box, floor), KidsArt.fill());
                place(moving(w), cx, floor + 6, moon * 1.35f, 0, flip, true);
                break;
            }
            default:
                if (last) rays(cx, box.centerY() + 20, Math.max(box.width(), h), Math.min(box.width(), h) * 0.48f);
                else write(context.getString(R.string.page_comic_draw), cx, box.bottom - 16, 24, box.width() - 40, KidsArt.fill(), false);
        }
        if (shot == CLOSE && h > 300) bubble(flip ? box.left + 88 : box.right - 88, box.top + 66, flip);
        if (shot != CLOSE) caption(last ? context.getString(R.string.page_comic_end) : next(captions), box, shot == BLANK && !last && h > 300);
        c.restore();
        c.drawPath(frame, KidsArt.stroke(7));
    }

    // ---- Décors à l'encre

    private void backdrop(Fresco.World w, RectF box, float floor) {
        float left = box.left - 60, right = box.right + 60, h = box.height();
        if (w.ground == Fresco.SPACE || w.ground == Fresco.SNOW)
            for (int n = 0; n < 26; n++) c.drawCircle(between(left, right), between(box.top, floor - h * 0.2f), between(1.8f, 4), KidsArt.fill());
        if (w.ground == Fresco.CITY) {
            for (float x = left; x < right; ) {
                float wide = between(38, 70), top = floor - h * between(0.25f, 0.62f);
                shape(rect(x, top, x + wide, floor + 5), 3);
                c.drawRect(x + wide * 0.7f, top, x + wide, floor, KidsArt.fill());
                for (float y = top + 14; y < floor - 12; y += 22) c.drawLine(x + 8, y, x + wide * 0.55f, y, KidsArt.stroke(4));
                x += wide;
            }
        } else if (w.ground == Fresco.SEA) {
            for (int row = 0; row < 4; row++) {
                Path wave = new Path();
                float y = floor - h * 0.05f + row * h * 0.07f, bend = between(0, 6);
                for (float x = left; x < right; x += 4) {
                    float at = y - 12 * (float) Math.abs(Math.sin(x / 34 + bend));
                    if (x == left) wave.moveTo(x, at);
                    else wave.lineTo(x, at);
                }
                c.drawPath(wave, KidsArt.stroke(row == 0 ? 5 : 3));
            }
            return;
        } else for (int n = 0; n < 3; n++) mountain(between(box.left, box.right), floor + 4, between(90, 150), h * between(0.34f, 0.62f));
        c.drawPath(ridge(box, floor), white());
        c.drawPath(ridge(box, floor), KidsArt.stroke(5));
        for (int n = 0; n < 12; n++) {
            float x = between(left, right), y = between(floor + 16, box.bottom);
            c.drawLine(x, y, x + between(16, 46), y, KidsArt.stroke(3));
        }
    }

    /** Une cime dont un versant est à l'ombre. */
    private void mountain(float x, float floor, float half, float tall) {
        Path p = new Path();
        p.moveTo(x - half, floor);
        p.lineTo(x - half * 0.45f, floor - tall * 0.52f);
        p.lineTo(x - half * 0.3f, floor - tall * 0.5f);
        p.lineTo(x, floor - tall);
        p.lineTo(x + half * 0.35f, floor - tall * 0.58f);
        p.lineTo(x + half * 0.5f, floor - tall * 0.55f);
        p.lineTo(x + half, floor);
        shape(p, 4);
        for (float t = 0.08f; t < 0.95f; t += 0.075f) {
            float y = floor - tall * (1 - t), from = x + half * 0.10f * (float) Math.sin(t * 21);
            c.drawLine(from, y, x + half * t * 0.86f, y + tall * 0.05f, KidsArt.stroke(3));
        }
    }

    private Path ridge(RectF box, float floor) {
        Path p = new Path();
        float left = box.left - 70, right = box.right + 70;
        p.moveTo(left, box.bottom + 60);
        for (float x = left; x < right; x += 6) p.lineTo(x, floor + 9 * (float) Math.sin((x - box.left) / 47) + 5 * (float) Math.sin((x - box.left) / 19));
        p.lineTo(right, box.bottom + 60);
        p.close();
        return p;
    }

    /** Rayons d'encre qui pointent vers le personnage. */
    private void rays(float cx, float cy, float reach, float free) {
        for (float a = 0; a < 360; a += between(5, 11)) {
            double t = Math.toRadians(a);
            float from = free * between(1.02f, 1.35f), wide = between(0.010f, 0.026f);
            Path p = new Path();
            p.moveTo(cx + from * (float) Math.cos(t), cy + from * (float) Math.sin(t));
            p.lineTo(cx + reach * (float) Math.cos(t - wide), cy + reach * (float) Math.sin(t - wide));
            p.lineTo(cx + reach * (float) Math.cos(t + wide), cy + reach * (float) Math.sin(t + wide));
            p.close();
            c.drawPath(p, KidsArt.fill());
        }
    }

    private void speed(RectF box) {
        for (float y = box.top - 10; y < box.bottom + 10; y += between(11, 24)) {
            boolean left = r.nextBoolean();
            float from = left ? box.left - 60 : box.right + 60, to = from + (left ? 1 : -1) * box.width() * between(0.25f, 0.62f), t = between(1.5f, 4);
            Path p = new Path();
            p.moveTo(from, y - t);
            p.lineTo(to, y);
            p.lineTo(from, y + t);
            p.close();
            c.drawPath(p, KidsArt.fill());
        }
    }

    private void hatching(RectF box) {
        float reach = box.height() + 80;
        for (float x = box.left - 60 - reach; x < box.right + 60; x += 13)
            c.drawLine(x, box.bottom + 40, x + reach, box.bottom + 40 - reach, KidsArt.stroke(3));
    }

    // ---- Textes et bulles

    /** Légende imprimée, ou début de phrase à continuer. */
    private void caption(String s, RectF box, boolean open) {
        Paint p = KidsArt.fill();
        p.setTextSize(27);
        p.setTypeface(Typeface.create("sans-serif-black", Typeface.ITALIC));
        float wide = Math.min(box.width() - 16, open ? box.width() - 16 : p.measureText(s) + 34);
        shape(rect(box.left + 8, box.top + 10, box.left + 8 + wide, box.top + (open ? 104 : 56)), 4);
        p.setTextAlign(Paint.Align.LEFT);
        float need = p.measureText(s);
        if (need > wide - 30) p.setTextSize(27 * (wide - 30) / need);
        c.drawText(s, box.left + 24, box.top + 42, p);
        if (!open) return;
        Paint dash = KidsArt.stroke(3);
        dash.setPathEffect(new DashPathEffect(new float[]{10, 9}, 0));
        c.drawLine(box.left + 24, box.top + 88, box.left + wide - 10, box.top + 88, dash);
    }

    private void bubble(float cx, float cy, boolean right) {
        Path p = new Path(), tail = new Path();
        p.addOval(new RectF(cx - 84, cy - 54, cx + 84, cy + 54), Path.Direction.CW);
        float s = right ? 1 : -1;
        tail.moveTo(cx + s * 12, cy + 40);
        tail.lineTo(cx + s * 66, cy + 92);
        tail.lineTo(cx + s * 52, cy + 26);
        tail.close();
        p.op(tail, Path.Op.UNION);
        shape(p, 5);
    }

    private void burst(float cx, float cy, String s) {
        Path p = new Path();
        for (int n = 0; n < 24; n++) {
            double a = Math.PI * n / 12;
            float k = n % 2 == 0 ? between(0.95f, 1.15f) : 0.74f, x = cx + 92 * k * (float) Math.cos(a), y = cy + 56 * k * (float) Math.sin(a);
            if (n == 0) p.moveTo(x, y);
            else p.lineTo(x, y);
        }
        c.save();
        c.rotate(-9, cx, cy);
        shape(p, 6);
        write(s, cx, cy + 13, 38, 124, KidsArt.fill(), true);
        c.restore();
    }

    private void title(String name, float edge, float slant) {
        Path p = new Path();
        p.moveTo(8, TOP);
        p.lineTo(side(edge, slant, TOP) - GAP, TOP);
        p.lineTo(side(edge, slant, BOTTOM) - GAP, BOTTOM);
        p.lineTo(8, BOTTOM);
        p.close();
        float cx = (8 + edge - Math.abs(slant)) / 2, room = edge - Math.abs(slant) - 40;
        c.save();
        c.clipPath(p);
        rays(cx, 210, 500, 150);
        if (worlds.size() < 2) place(emblem(worlds.get(0)), cx, 300, 200, 0, false, false);
        else {
            place(emblem(worlds.get(0)), cx - 58, 250, 150, 0, false, false);
            place(emblem(worlds.get(1)), cx + 58, 330, 150, 0, false, false);
        }
        Path band = new Path();
        band.moveTo(0, 372);
        band.lineTo(edge + 60, 350);
        band.lineTo(edge + 60, 500);
        band.lineTo(0, 522);
        band.close();
        c.drawPath(band, name.isEmpty() ? white() : KidsArt.fill());
        c.drawPath(band, KidsArt.stroke(6));
        c.save();
        c.rotate(-3, cx, 440);
        Paint ink = name.isEmpty() ? KidsArt.fill() : white();
        write(context.getString(name.isEmpty() ? R.string.page_comic_mine : R.string.page_comic_of), cx, 414, 32, room, ink, false);
        if (name.isEmpty()) {
            Paint dash = KidsArt.stroke(3);
            dash.setPathEffect(new DashPathEffect(new float[]{10, 9}, 0));
            c.drawLine(cx - room / 2 + 10, 480, cx + room / 2 - 10, 480, dash);
        } else write(name.toUpperCase(context.getResources().getConfiguration().getLocales().get(0)), cx, 480, 62, room, ink, true);
        c.restore();
        c.restore();
        c.drawPath(p, KidsArt.stroke(7));
    }

    private void write(String s, float cx, float baseline, float size, float max, Paint p, boolean bold) {
        p.setTypeface(Typeface.create(bold ? "sans-serif-black" : "sans-serif-medium", bold ? Typeface.ITALIC : Typeface.NORMAL));
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(size);
        float w = p.measureText(s);
        if (w > max) p.setTextSize(size * max / w);
        c.drawText(s, cx, baseline, p);
    }

    // ---- Dessins

    private static String emblem(Fresco.World w) { return SMILES.contains(w.icon) ? w.scenery[0] : w.icon; }

    private String fresh(String[] from) {
        String s = from[r.nextInt(from.length)];
        for (int i = 0; i < 12 && recent.contains(s); i++) s = from[r.nextInt(from.length)];
        recent.add(s);
        if (recent.size() > 6) recent.remove(0);
        return s;
    }

    /** Un personnage entier : une tête seule ne court pas et ne fait pas une belle ombre. */
    private String moving(Fresco.World w) { return fresh(only(w, Fresco.HEADS + SMILES)); }

    private static String[] only(Fresco.World w, String without) {
        List<String> kept = new ArrayList<>();
        for (String s : w.heroes) if (!without.contains(s)) kept.add(s);
        return kept.toArray(new String[0]);
    }

    /** Un dessin posé sur le papier, opaque ; {@code shadow} : en silhouette, tout noir. */
    private void place(String s, float cx, float bottom, float size, float angle, boolean mirror, boolean shadow) {
        Path p = KidsArt.iconPath(font, s, new RectF(-size / 2, -size / 2, size / 2, size / 2));
        RectF b = new RectF();
        p.computeBounds(b, true);
        Matrix m = new Matrix();
        if (mirror) m.postScale(-1, 1);
        m.postRotate(angle);
        m.postTranslate(cx, bottom - b.bottom);
        p.transform(m);
        p.computeBounds(b, true);
        // Le moins d'épaississement possible, pour garder un contour net, mais assez pour que la forme soit pleine.
        float side = Math.max(b.width(), b.height());
        int extra = shadow ? 0 : 5, color = shadow ? Color.BLACK : Color.WHITE, whole = 0;
        Bitmap shape = null;
        for (float k : new float[]{0.05f, 0.025f, 0.012f}) {
            int[] area = {0};
            Bitmap finer = silhouette(p, b, Math.max(extra + 2, Math.min(MARGIN - 6, Math.round(side * k))), extra, color, area);
            if (shape != null && area[0] < 0.82f * whole) break;
            if (shape == null) whole = area[0];
            shape = finer;
        }
        c.drawBitmap(shape, b.left - MARGIN, b.top - MARGIN, null);
        c.drawPath(p, KidsArt.fill());
    }

    private static final int MARGIN = 24;

    /**
     * La forme pleine d'un dessin au trait. Les traits des icônes ne se rejoignent pas toujours : on les épaissit pour
     * boucher les trous, on garde ce que le blanc du dehors n'atteint pas, puis on rogne d'autant, moins {@code extra}.
     */
    private static Bitmap silhouette(Path p, RectF b, int grow, int extra, int color, int[] area) {
        int w = (int) Math.ceil(b.width()) + 2 * MARGIN, h = (int) Math.ceil(b.height()) + 2 * MARGIN;
        Bitmap image = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(image);
        canvas.translate(MARGIN - b.left, MARGIN - b.top);
        canvas.drawPath(p, KidsArt.fill());
        canvas.drawPath(p, KidsArt.stroke(grow * 2));
        int[] px = new int[w * h];
        image.getPixels(px, 0, w, 0, 0, w, h);
        boolean[] out = new boolean[w * h];
        int[] stack = new int[w * h];
        int n = 0;
        out[0] = true;
        stack[n++] = 0;
        while (n > 0) {
            int at = stack[--n], x = at % w;
            for (int to : new int[]{x > 0 ? at - 1 : -1, x < w - 1 ? at + 1 : -1, at - w, at + w})
                if (to >= 0 && to < out.length && !out[to] && (px[to] >>> 24) < 128) {
                    out[to] = true;
                    stack[n++] = to;
                }
        }
        // Le dehors, élargi d'un disque, reprend ce que l'épaississement avait ajouté.
        int cut = grow - extra;
        Arrays.fill(px, color);
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int at = y * w + x;
                if (!out[at]) continue;
                px[at] = 0;
                boolean edge = x > 0 && !out[at - 1] || x < w - 1 && !out[at + 1] || y > 0 && !out[at - w] || y < h - 1 && !out[at + w];
                if (!edge) continue;
                for (int dy = -cut; dy <= cut; dy++)
                    for (int dx = -cut; dx <= cut; dx++)
                        if (dx * dx + dy * dy <= cut * cut && y + dy >= 0 && y + dy < h && x + dx >= 0 && x + dx < w) px[(y + dy) * w + x + dx] = 0;
            }
        for (int v : px) if (v != 0) area[0]++;
        image.setPixels(px, 0, w, 0, 0, w, h);
        return image;
    }

    private static Paint white() { return Fresco.white(); }

    private static Path rect(float l, float t, float right, float b) { return Fresco.rect(l, t, right, b); }

    private void shape(Path p, float line) {
        c.drawPath(p, white());
        c.drawPath(p, KidsArt.stroke(line));
    }
}
