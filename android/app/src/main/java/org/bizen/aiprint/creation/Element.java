package org.bizen.aiprint.creation;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import org.json.JSONException;
import org.json.JSONObject;

/** Une icône ou un texte posé sur la page. Mesures en unités de 576 par largeur de papier. */
public final class Element {
    public static final int PLAIN = 0, OUTLINE = 1, INVERTED = 2;
    public static final float MIN_SIZE = 24, MAX_SIZE = 1400;
    private static final float UNIT = 100;

    /** Police du texte ; null pour une icône. */
    public String font;
    public String text;
    /** Centre de l'élément. */
    public float x, y;
    /** Hauteur des lettres, ou côté de l'icône. */
    public float size;
    public float angle;
    public boolean mirrored;
    public int style;

    private Path path;
    private RectF bounds;
    private String cached;

    public static Element icon(String icon, float x, float y) {
        Element e = new Element();
        e.text = icon;
        e.x = x;
        e.y = y;
        e.size = 200;
        return e;
    }

    public static Element text(String text, String font, float x, float y) {
        Element e = icon(text, x, y);
        e.font = font;
        e.size = 90;
        return e;
    }

    public boolean isIcon() { return font == null; }

    public void resize(float wanted) { size = Math.max(MIN_SIZE, Math.min(MAX_SIZE, wanted)); }

    /** Contour centré sur l'origine, pour une taille de 100. */
    private void prepare(Context c) {
        String key = font + "\n" + text;
        if (key.equals(cached)) return;
        cached = key;
        path = new Path();
        Paint p = new Paint();
        p.setTypeface(isIcon() ? Fonts.icons(c) : Fonts.get(c, font));
        p.setTextSize(UNIT);
        p.setTextAlign(Paint.Align.CENTER);
        String[] lines = text.split("\n");
        for (int i = 0; i < lines.length; i++) {
            Path line = new Path();
            p.getTextPath(lines[i], 0, lines[i].length(), 0, i * p.getFontSpacing(), line);
            path.addPath(line);
        }
        bounds = new RectF();
        path.computeBounds(bounds, true);
        Matrix m = new Matrix();
        m.setTranslate(-bounds.centerX(), -bounds.centerY());
        float side = Math.max(bounds.width(), bounds.height());
        if (isIcon() && side > 0) m.postScale(UNIT / side, UNIT / side);
        path.transform(m);
        path.computeBounds(bounds, true);
    }

    /** Boîte de l'élément autour de son centre, avant rotation. */
    public RectF box(Context c) {
        prepare(c);
        float k = size / UNIT, pad = style == INVERTED ? padding() : 0;
        return new RectF(bounds.left * k - pad, bounds.top * k - pad, bounds.right * k + pad, bounds.bottom * k + pad);
    }

    private float padding() { return size * (isIcon() ? 0.12f : 0.25f); }

    public void draw(Context c, Canvas canvas, int ink, int paper) {
        RectF box = box(c);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(ink);
        canvas.save();
        canvas.translate(x, y);
        canvas.rotate(angle);
        if (style == INVERTED) {
            float r = Math.min(box.width(), box.height()) * 0.18f;
            canvas.drawRoundRect(box, r, r, p);
            p.setColor(paper);
        }
        float k = size / UNIT;
        canvas.scale(mirrored ? -k : k, k);
        if (style == OUTLINE) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setStrokeWidth(3.5f / k);
        }
        canvas.drawPath(path, p);
        canvas.restore();
    }

    /** Vrai si le point de la page touche l'élément, à {@code slack} près. */
    public boolean contains(Context c, float px, float py, float slack) {
        float[] p = {px - x, py - y};
        Matrix m = new Matrix();
        m.setRotate(-angle);
        m.mapPoints(p);
        RectF b = box(c);
        b.inset(-slack, -slack);
        return b.contains(p[0], p[1]);
    }

    public Element copy() {
        try {
            return fromJson(toJson());
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject().put("text", text).put("x", x).put("y", y).put("size", size)
                .put("angle", angle).put("mirrored", mirrored).put("style", style);
        return isIcon() ? o : o.put("font", font);
    }

    static Element fromJson(JSONObject o) throws JSONException {
        Element e = new Element();
        e.text = o.getString("text");
        e.font = o.has("font") ? o.getString("font") : null;
        e.x = (float) o.getDouble("x");
        e.y = (float) o.getDouble("y");
        e.resize((float) o.getDouble("size"));
        e.angle = (float) o.optDouble("angle", 0);
        e.mirrored = o.optBoolean("mirrored");
        e.style = o.optInt("style");
        return e;
    }
}
