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
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import org.bizen.aiprint.R;
import org.bizen.aiprint.doc.BlockRenderer;
import org.bizen.aiprint.printer.Dither;
import org.bizen.aiprint.printer.MonoImage;

/**
 * Dessine les pages du mode enfant, en noir et blanc, à la largeur de l'imprimante.
 * Toutes les mesures sont données pour un papier de 576 points.
 */
public final class KidsArt {
    private static final int W = 576;
    /** Côté de la grille de mots mêlés. */
    static final int GRID = 10;
    private static Typeface icons;

    private final Context context;
    private final Typeface font;
    private final int width;

    public KidsArt(Context c, int width) {
        this.width = width;
        context = c;
        font = iconFont(c);
    }

    public static synchronized Typeface iconFont(Context c) {
        if (icons == null) icons = Typeface.createFromAsset(c.getAssets(), "icones.ttf");
        return icons;
    }

    // ---- Outils de dessin

    /** Une page de papier : on dessine en unités de 576 points, puis on obtient les points imprimés. */
    private final class Page {
        final Bitmap bitmap;
        final Canvas c;

        Page(int height) {
            float k = width / (float) W;
            bitmap = Bitmap.createBitmap(width, Math.max(1, Math.round(height * k)), Bitmap.Config.ARGB_8888);
            bitmap.eraseColor(Color.WHITE);
            c = new Canvas(bitmap);
            c.scale(k, k);
        }

        MonoImage ink() { return BlockRenderer.inkFromText(bitmap); }

        void icon(String s, float cx, float cy, float size) {
            c.drawPath(iconPath(font, s, new RectF(cx - size / 2, cy - size / 2, cx + size / 2, cy + size / 2)), fill());
        }

        /** Texte centré, réduit s'il dépasse {@code max}. */
        void text(String s, float cx, float baseline, float size, float max, boolean bold) {
            Paint p = fill();
            p.setTypeface(Typeface.create(bold ? "sans-serif-black" : "sans-serif-medium", Typeface.NORMAL));
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(size);
            float w = p.measureText(s);
            if (w > max) p.setTextSize(size * max / w);
            c.drawText(s, cx, baseline, p);
        }

        void frame(float l, float t, float r, float b, float radius, float stroke) {
            c.drawRoundRect(l, t, r, b, radius, radius, stroke(stroke));
        }

        /** Pointillés à découper aux ciseaux. */
        void cut(float x1, float y1, float x2, float y2) {
            Paint p = stroke(2.5f);
            p.setPathEffect(new DashPathEffect(new float[]{10, 9}, 0));
            Path line = new Path();
            line.moveTo(x1, y1);
            line.lineTo(x2, y2);
            c.drawPath(line, p);
        }
    }

    static Paint fill() {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.BLACK);
        return p;
    }

    static Paint stroke(float w) {
        Paint p = fill();
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(w);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeCap(Paint.Cap.ROUND);
        return p;
    }

    /** Contour d'une icône, agrandi pour remplir le cadre. */
    public static Path iconPath(Typeface font, String s, RectF into) {
        Paint p = new Paint();
        p.setTypeface(font);
        p.setTextSize(400);
        Path path = new Path();
        p.getTextPath(s, 0, s.length(), 0, 0, path);
        RectF bounds = new RectF();
        path.computeBounds(bounds, true);
        Matrix m = new Matrix();
        m.setRectToRect(bounds, into, Matrix.ScaleToFit.CENTER);
        path.transform(m);
        return path;
    }

    // ---- Dessins

    public MonoImage big(String icon) {
        Page p = new Page(570);
        p.icon(icon, W / 2f, 285, 540);
        return p.ink();
    }

    /** Six petits dessins à découper. */
    public MonoImage stickers(String icon) {
        Page p = new Page(400);
        for (int i = 0; i < 6; i++) p.icon(icon, 96 + 192 * (i % 3), 100 + 200 * (i / 3), 156);
        p.cut(192, 0, 192, 400);
        p.cut(384, 0, 384, 400);
        p.cut(0, 200, W, 200);
        return p.ink();
    }

    /** Carte encadrée, avec une légende. */
    public MonoImage card(String icon, String caption) {
        Page p = new Page(700);
        p.frame(8, 8, 568, 692, 40, 7);
        p.frame(22, 22, 554, 678, 30, 2.5f);
        p.icon(icon, W / 2f, 300, 440);
        p.text(Names.of(context, caption), W / 2f, 625, 62, 480, true);
        return p.ink();
    }

    /** Image composée à partir des mots choisis, quand le serveur ne peut pas dessiner. */
    public MonoImage collage(List<Catalog.Word> who, Catalog.Word how, Catalog.Word where, List<Catalog.Word> with,
            String sentence) {
        Page p = new Page(860);
        p.frame(8, 8, 568, 852, 40, 7);
        if (where != null) p.icon(where.icon, W / 2f, 150, 210);
        float top = where == null ? 80 : 270;
        float size = who.size() > 1 ? 240 : Math.min(360, 640 - top);
        float cy = who.size() > 1 ? top + 185 : top + size / 2 + 10;
        for (int i = 0; i < who.size(); i++)
            p.icon(who.get(i).icon, who.size() > 1 ? 160 + 256 * i : W / 2f, cy, size);
        if (how != null) p.icon(how.icon, 90, 120, 110);
        if (with.size() > 0) p.icon(with.get(0).icon, 480, 120, 110);
        if (with.size() > 1) p.icon(with.get(1).icon, 480, 250, 100);
        List<String> lines = wrap(sentence, 26);
        for (int i = 0; i < lines.size(); i++)
            p.text(lines.get(i), W / 2f, 750 + 38 * i - 19 * (lines.size() - 1), 34, 500, false);
        return p.ink();
    }

    private static List<String> wrap(String s, int max) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : s.split(" ")) {
            if (line.length() > 0 && line.length() + 1 + word.length() > max) {
                out.add(line.toString());
                line.setLength(0);
            }
            if (line.length() > 0) line.append(' ');
            line.append(word);
        }
        out.add(line.toString());
        return out;
    }

    // ---- Coloriages

    /** Rosace à colorier : des couronnes de motifs, différentes à chaque tirage. */
    public MonoImage mandala(long seed) {
        Random r = new Random(seed);
        Page p = new Page(W);
        Canvas c = p.c;
        c.translate(W / 2f, W / 2f);
        Paint line = stroke(4);
        int n = new int[]{8, 10, 12}[r.nextInt(3)];
        float inner = 34;
        c.drawCircle(0, 0, 14, line);
        c.drawCircle(0, 0, inner, line);
        float[] thick = {62, 74, 80};
        int last = -1;
        for (float t : thick) {
            float outer = inner + t;
            int kind;
            do kind = r.nextInt(6); while (kind == last);
            last = kind;
            int count = inner > 90 ? n * 2 : n;
            for (int i = 0; i < count; i++) {
                c.save();
                c.rotate(360f * i / count);
                motif(c, line, kind, inner, outer, (float) (Math.PI * (inner + outer) / 2 / count));
                c.restore();
            }
            c.drawCircle(0, 0, outer, line);
            inner = outer;
        }
        for (int i = 0; i < n * 2; i++) {
            c.save();
            c.rotate(360f * i / (n * 2));
            float half = (float) (Math.PI * inner / (n * 2));
            RectF arc = new RectF(-half * 0.96f, -inner - 30, half * 0.96f, -inner + 30);
            c.drawArc(arc, 180, 180, false, line);
            c.restore();
        }
        return p.ink();
    }

    /** Un motif entre deux cercles, dessiné vers le haut ; {@code half} est sa demi-largeur disponible. */
    private static void motif(Canvas c, Paint line, int kind, float in, float out, float half) {
        float mid = (in + out) / 2, h = out - in;
        Path p = new Path();
        switch (kind) {
            case 0: // pétale
            case 1: // pétale double
                for (float s = 1; s > (kind == 1 ? 0.3f : 0.9f); s -= 0.5f) {
                    p.moveTo(0, -in);
                    p.quadTo(half * 1.5f * s, -mid, 0, -in - h * s);
                    p.quadTo(-half * 1.5f * s, -mid, 0, -in);
                }
                break;
            case 2: // ronds
                p.addCircle(0, -mid, Math.min(half, h / 2) * 0.86f, Path.Direction.CW);
                p.addCircle(0, -mid, Math.min(half, h / 2) * 0.36f, Path.Direction.CW);
                break;
            case 3: // dents
                p.moveTo(-half * in / mid, -in);
                p.lineTo(0, -out + 4);
                p.lineTo(half * in / mid, -in);
                break;
            case 4: // losange
                p.moveTo(0, -in);
                p.lineTo(half * 0.8f, -mid);
                p.lineTo(0, -out);
                p.lineTo(-half * 0.8f, -mid);
                p.close();
                break;
            default: // cœur
                float s = Math.min(half, h / 2) * 0.9f;
                p.moveTo(0, -mid + s);
                p.cubicTo(-s * 1.7f, -mid - s * 0.2f, -s * 0.7f, -mid - s * 1.4f, 0, -mid - s * 0.4f);
                p.cubicTo(s * 0.7f, -mid - s * 1.4f, s * 1.7f, -mid - s * 0.2f, 0, -mid + s);
        }
        c.drawPath(p, line);
    }

    // ---- Labyrinthes et jeux

    /** Labyrinthe à une seule solution ; niveau de 0 (facile) à 2 (difficile). */
    /** level : 0 à 4, des couloirs très larges aux plus serrés. */
    public MonoImage maze(String from, String to, String hint, int level, long seed) {
        int cols = new int[]{4, 7, 11, 16, 21}[level], rows = new int[]{5, 8, 13, 20, 26}[level];
        boolean[][] right = new boolean[rows][cols], down = new boolean[rows][cols]; // passages ouverts
        carve(right, down, new Random(seed));
        float cell = 548f / cols, x0 = 14, y0 = 190;
        Page p = new Page(Math.round(y0 + rows * cell + 140));
        p.text(Names.of(context, hint), W / 2f, 40, 32, 550, false);
        p.icon(from, x0 + Math.min(cell, 78) / 2 + 30, 122, 104);
        p.icon(to, x0 + 548 - Math.min(cell, 78) / 2 - 30, y0 + rows * cell + 72, 104);
        Paint wall = stroke(level < 2 ? 7 : level == 4 ? 4 : 5);
        float x1 = x0 + 548, y1 = y0 + rows * cell;
        p.c.drawLine(x0 + cell, y0, x1, y0, wall); // entrée en haut à gauche
        p.c.drawLine(x0, y1, x1 - cell, y1, wall); // sortie en bas à droite
        p.c.drawLine(x0, y0, x0, y1, wall);
        p.c.drawLine(x1, y0, x1, y1, wall);
        for (int y = 0; y < rows; y++)
            for (int x = 0; x < cols; x++) {
                float r = x0 + (x + 1) * cell, b = y0 + (y + 1) * cell;
                if (x < cols - 1 && !right[y][x]) p.c.drawLine(r, b - cell, r, b, wall);
                if (y < rows - 1 && !down[y][x]) p.c.drawLine(r - cell, b, r, b, wall);
            }
        return p.ink();
    }

    /** Parcours en profondeur : chaque case est atteinte une seule fois. */
    static void carve(boolean[][] right, boolean[][] down, Random r) {
        int rows = right.length, cols = right[0].length;
        boolean[] seen = new boolean[rows * cols];
        int[] stack = new int[rows * cols];
        int depth = 1;
        seen[0] = true;
        while (depth > 0) {
            int at = stack[depth - 1], x = at % cols, y = at / cols;
            int[] open = new int[4];
            int n = 0;
            if (x > 0 && !seen[at - 1]) open[n++] = at - 1;
            if (x < cols - 1 && !seen[at + 1]) open[n++] = at + 1;
            if (y > 0 && !seen[at - cols]) open[n++] = at - cols;
            if (y < rows - 1 && !seen[at + cols]) open[n++] = at + cols;
            if (n == 0) {
                depth--;
                continue;
            }
            int next = open[r.nextInt(n)];
            if (next == at + 1) right[y][x] = true;
            else if (next == at - 1) right[y][x - 1] = true;
            else if (next == at + cols) down[y][x] = true;
            else down[y - 1][x] = true;
            seen[next] = true;
            stack[depth++] = next;
        }
    }

    /** Mots mêlés : six noms du thème cachés dans une grille. */
    public MonoImage wordSearch(Catalog.Theme theme, long seed) { return wordSearch(theme, seed, false); }

    /** hard : une grille plus grande, plus de mots, et certains à l'envers. */
    public MonoImage wordSearch(Catalog.Theme theme, long seed, boolean hard) {
        Random r = new Random(seed);
        int size = hard ? GRID + 3 : GRID;
        char[][] grid = new char[size][size];
        List<Catalog.Drawing> hidden = hide(theme, grid, r, hard);
        Page p = new Page(700 + 62 * ((hidden.size() + 1) / 2));
        p.text(context.getString(R.string.page_search, Names.of(context, theme.name)), W / 2f, 44, 38, 550, true);
        float cell = 550f / size, x0 = 13, y0 = 70;
        p.frame(x0, y0, x0 + size * cell, y0 + size * cell, 18, 5);
        for (int y = 0; y < size; y++)
            for (int x = 0; x < size; x++)
                p.text(String.valueOf(grid[y][x]), x0 + (x + 0.5f) * cell, y0 + (y + 0.74f) * cell, hard ? 31 : 38, cell, false);
        for (int i = 0; i < hidden.size(); i++) {
            float x = i % 2 == 0 ? 0 : W / 2f, y = 665 + 62 * (i / 2);
            p.icon(hidden.get(i).icon, x + 36, y + 14, 50);
            p.text(letters(Names.of(context, hidden.get(i).name)), x + 172, y + 25, 30, 205, false);
        }
        return p.ink();
    }

    private boolean canHide(Catalog.Drawing d) {
        String name = Names.of(context, d.name);
        int n = letters(name).length();
        return name.matches("\\p{L}+") && n >= 3 && n <= GRID;
    }

    /** Vrai si le thème a au moins six noms d'un seul mot à cacher dans une grille. */
    public boolean hasWordSearch(Catalog.Theme theme) {
        int n = 0;
        for (Catalog.Drawing d : theme.drawings) if (canHide(d)) n++;
        return n >= 6;
    }

    /** Place les mots, puis complète. Rend les mots réellement placés. */
    private List<Catalog.Drawing> hide(Catalog.Theme theme, char[][] grid, Random r, boolean hard) {
        int size = grid.length;
        List<Catalog.Drawing> pool = new ArrayList<>(java.util.Arrays.asList(theme.drawings)), placed = new ArrayList<>();
        Collections.shuffle(pool, r);
        int[][] ways = hard ? new int[][]{{1, 0}, {0, 1}, {1, 1}, {-1, 0}, {0, -1}, {1, -1}} : new int[][]{{1, 0}, {0, 1}, {1, 1}};
        for (Catalog.Drawing d : pool) {
            String word = letters(Names.of(context, d.name));
            if (placed.size() == (hard ? 10 : 6) || !canHide(d)) continue;
            for (int attempt = 0; attempt < 200; attempt++) {
                int[] way = ways[r.nextInt(ways.length)];
                int x = r.nextInt(size), y = r.nextInt(size), i = 0;
                int endX = x + way[0] * (word.length() - 1), endY = y + way[1] * (word.length() - 1);
                if (endX < 0 || endY < 0 || endX >= size || endY >= size) continue;
                while (i < word.length()) {
                    char there = grid[y + i * way[1]][x + i * way[0]];
                    if (there != 0 && there != word.charAt(i)) break;
                    i++;
                }
                if (i < word.length()) continue;
                for (i = 0; i < word.length(); i++) grid[y + i * way[1]][x + i * way[0]] = word.charAt(i);
                placed.add(d);
                break;
            }
        }
        // Presque pas de voyelles : aucun autre mot ne se forme par hasard.
        String filler = "BCDFGHJKLMNPQRSTVXZE";
        for (char[] row : grid) for (int x = 0; x < size; x++) if (row[x] == 0) row[x] = filler.charAt(r.nextInt(filler.length()));
        return placed;
    }

    /** Majuscules sans accent, sauf les lettres à part entière de l'allemand et de l'espagnol. */
    static String letters(String s) {
        StringBuilder out = new StringBuilder();
        for (char c : s.toUpperCase(Locale.ROOT).replace("Œ", "OE").toCharArray()) // ß devient SS
            out.append("ÄÖÜÑ".indexOf(c) >= 0 ? String.valueOf(c)
                    : Normalizer.normalize(String.valueOf(c), Normalizer.Form.NFD).replaceAll("[^A-Z]", ""));
        return out.toString();
    }

    /** Six paires de cartes à découper. */
    public MonoImage memory(Catalog.Theme theme, long seed) { return memory(theme, seed, 3, 4); }

    /** Cartes à découper, par paires. */
    public MonoImage memory(Catalog.Theme theme, long seed, int columns, int rows) {
        Random r = new Random(seed);
        List<Catalog.Drawing> pool = new ArrayList<>(java.util.Arrays.asList(theme.drawings));
        Collections.shuffle(pool, r);
        int pairs = columns * rows / 2;
        List<Catalog.Drawing> cards = new ArrayList<>(pool.subList(0, pairs));
        cards.addAll(pool.subList(0, pairs));
        Collections.shuffle(cards, r);
        float side = (float) W / columns;
        int bottom = Math.round(60 + rows * side);
        Page p = new Page(bottom);
        p.text(context.getString(R.string.page_memory), W / 2f, 40, 34, 550, true);
        for (int i = 0; i < cards.size(); i++) p.icon(cards.get(i).icon, side * (i % columns + 0.5f), 60 + side * (i / columns + 0.5f), side * 0.76f);
        for (int i = 0; i <= rows; i++) p.cut(2, 60 + side * i - (i == rows ? 3 : 0), W - 2, 60 + side * i - (i == rows ? 3 : 0));
        for (int i = 0; i <= columns; i++) {
            float x = i == 0 ? 2 : i == columns ? W - 2 : side * i;
            p.cut(x, 60, x, bottom - 2);
        }
        return p.ink();
    }

    /** Quatre grilles de morpion. */
    public MonoImage ticTacToe() {
        Page p = new Page(630);
        p.text(context.getString(R.string.page_tictactoe), W / 2f, 44, 42, 400, true);
        Paint line = stroke(6);
        for (int g = 0; g < 4; g++) {
            float x = 24 + 288 * (g % 2), y = 80 + 280 * (g / 2), s = 80;
            for (int i = 1; i < 3; i++) {
                p.c.drawLine(x + i * s, y, x + i * s, y + 3 * s, line);
                p.c.drawLine(x, y + i * s, x + 3 * s, y + i * s, line);
            }
        }
        return p.ink();
    }

    /** Grille de points : chacun son tour trace un trait, qui ferme un carré le gagne. */
    public MonoImage dots() {
        Page p = new Page(700);
        p.text(context.getString(R.string.page_dots), W / 2f, 44, 42, 500, true);
        p.text(context.getString(R.string.page_dots_rule), W / 2f, 86, 24, 560, false);
        for (int y = 0; y < 9; y++)
            for (int x = 0; x < 9; x++) p.c.drawCircle(32 + 64 * x, 140 + 64 * y, 6, fill());
        return p.ink();
    }

    // ---- Photo

    /** Vraie photo, tramée. {@code frame} : 0 toute la largeur, 1 polaroïd avec sa légende, 2 cadre étoilé. */
    public MonoImage photo(Bitmap photo, int frame, String caption) {
        int margin = frame == 0 ? 0 : frame == 1 ? 34 : 62;
        float w = W - 2 * margin, ratio = photo.getHeight() / (float) photo.getWidth();
        // Un panorama serait illisible, une capture d'écran sans fin gâcherait du papier.
        float h = w * (frame == 1 ? Math.max(0.75f, Math.min(1.2f, ratio)) : Math.max(0.5f, Math.min(2f, ratio)));
        Page p = new Page(Math.round(h + (frame == 0 ? 0 : frame == 1 ? margin + 130 : 2 * margin)));
        float bottom = margin + h;
        if (frame == 1) {
            p.frame(5, 5, W - 5, bottom + 125, 14, 5);
            p.text(caption, W / 2f, bottom + 82, 46, w - 20, true);
        } else if (frame == 2) {
            String[] around = {"⭐", "❤"};
            int across = 7, down = Math.max(2, Math.round((h + margin) / ((W - margin) / 6f)));
            for (int i = 0; i < across; i++) {
                float x = margin / 2f + (W - margin) * i / (across - 1f);
                p.icon(around[i % 2], x, margin / 2f, 44);
                p.icon(around[(i + down) % 2], x, bottom + margin / 2f, 44);
            }
            for (int i = 1; i < down; i++) {
                float y = margin / 2f + (h + margin) * i / down;
                p.icon(around[i % 2], margin / 2f, y, 44);
                p.icon(around[i % 2], W - margin / 2f, y, 44);
            }
            p.frame(margin - 2, margin - 2, W - margin + 2, bottom + 2, 4, 5);
        }
        MonoImage out = p.ink();
        float k = width / (float) W;
        int left = Math.round(margin * k), pw = width - 2 * left, ph = Math.min(out.height - left, Math.round(h * k));
        Bitmap small = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888);
        small.eraseColor(Color.WHITE);
        // La partie gardée est plutôt vers le haut : les visages y sont.
        float scale = Math.max(pw / (float) photo.getWidth(), ph / (float) photo.getHeight());
        Matrix m = new Matrix();
        m.setScale(scale, scale);
        m.postTranslate((pw - photo.getWidth() * scale) / 2, (ph - photo.getHeight() * scale) * 0.3f);
        new Canvas(small).drawBitmap(photo, m, new Paint(Paint.FILTER_BITMAP_FLAG));
        int[] gray = BlockRenderer.toGray(small);
        Dither.levels(gray);
        MonoImage dots = Dither.photo(gray, pw, ph);
        for (int y = 0; y < ph; y++)
            for (int x = 0; x < pw; x++) if (dots.get(x, y)) out.set(left + x, left + y);
        return out;
    }

    // ---- Prénom, diplômes, marque-pages

    public MonoImage nameTag(String name, String icon) {
        Page p = new Page(260);
        p.frame(6, 6, 570, 254, 44, 7);
        p.icon(icon, 122, 130, 176);
        p.text(name, 390, 158, 90, 310, true);
        return p.ink();
    }

    public MonoImage door(String name, String icon) {
        Page p = new Page(760);
        p.frame(6, 6, 570, 754, 44, 8);
        p.frame(24, 24, 552, 736, 32, 3);
        p.text(context.getString(R.string.page_room), W / 2f, 110, 54, 480, false);
        p.text(name, W / 2f, 235, 120, 490, true);
        p.icon(icon, W / 2f, 495, 410);
        return p.ink();
    }

    /** Quatre étiquettes à coller sur les cahiers. */
    public MonoImage labels(String name, String icon) {
        Page p = new Page(4 * 150);
        for (int i = 0; i < 4; i++) {
            float y = 150 * i;
            p.icon(icon, 74, y + 75, 104);
            p.text(name, 350, y + 96, 62, 400, true);
            if (i > 0) p.cut(0, y, W, y);
        }
        return p.ink();
    }

    public MonoImage diploma(String icon, String title, String name) {
        Page p = new Page(940);
        p.frame(6, 6, 570, 934, 30, 9);
        p.frame(24, 24, 552, 916, 20, 3);
        for (int i = 0; i < 4; i++) p.icon(Catalog.STAR, i % 2 == 0 ? 70 : 506, i < 2 ? 72 : 868, 56);
        p.text(context.getString(R.string.page_diploma), W / 2f, 108, 74, 350, true);
        p.icon(icon, W / 2f, 295, 280);
        p.text(Names.of(context, title), W / 2f, 520, 58, 490, true);
        p.text(context.getString(R.string.page_awarded), W / 2f, 590, 36, 480, false);
        if (name.isEmpty()) p.cut(100, 690, 476, 690);
        else p.text(name, W / 2f, 690, 92, 470, true);
        p.text(context.getResources().getStringArray(R.array.page_praise)[0], W / 2f, 780, 50, 480, true);
        p.text(context.getString(R.string.page_date), 140, 868, 32, 80, false);
        p.cut(185, 872, 430, 872);
        return p.ink();
    }

    /** Six bons points à découper. */
    public MonoImage rewards(long seed) {
        String[] words = context.getResources().getStringArray(R.array.page_praise);
        Random r = new Random(seed);
        Catalog.Drawing[] pool = Catalog.THEMES[r.nextInt(Catalog.THEMES.length)].drawings;
        int start = r.nextInt(pool.length);
        Page p = new Page(3 * 290);
        for (int i = 0; i < 6; i++) {
            float x = 144 + 288 * (i % 2), y = 290 * (i / 2);
            p.c.drawCircle(x, y + 145, 128, stroke(5));
            p.icon(pool[(start + i) % pool.length].icon, x, y + 116, 126);
            p.text(words[i], x, y + 220, 32, 170, true);
        }
        p.cut(288, 0, 288, 870);
        p.cut(0, 290, W, 290);
        p.cut(0, 580, W, 580);
        return p.ink();
    }

    /** Marque-page : une colonne de dessins du thème, avec le prénom en bas. */
    public MonoImage bookmark(Catalog.Theme theme, String name, long seed) {
        List<Catalog.Drawing> pool = new ArrayList<>(java.util.Arrays.asList(theme.drawings));
        Collections.shuffle(pool, new Random(seed));
        int h = 1500;
        Page p = new Page(h);
        p.frame(78, 6, 498, h - 6, 40, 7);
        p.c.drawCircle(W / 2f, 62, 22, stroke(5));
        for (int i = 0; i < 4; i++) {
            p.icon(pool.get(i).icon, W / 2f, 255 + 300 * i, 250);
            if (i < 3) for (int d = -1; d < 2; d++) p.c.drawCircle(W / 2f + 40 * d, 405 + 300 * i, 7, fill());
        }
        p.text(name.isEmpty() ? context.getString(R.string.page_reading) : name, W / 2f, 1420, 80, 370, true);
        return p.ink();
    }
}
