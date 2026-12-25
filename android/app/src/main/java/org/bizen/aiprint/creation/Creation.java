package org.bizen.aiprint.creation;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import java.util.ArrayList;
import java.util.List;
import org.bizen.aiprint.doc.BlockRenderer;
import org.bizen.aiprint.printer.MonoImage;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Une page composée librement : des éléments superposés, dans l'ordre, et un cadre. */
public final class Creation {
    public static final int WIDTH = 576;
    public static final int MIN_HEIGHT = 192, MAX_HEIGHT = 1920, STEP = 96;
    public static final int FRAMES = 5;

    public final List<Element> elements = new ArrayList<>();
    public int height = WIDTH;
    /** 0 : aucun, 1 : simple, 2 : double, 3 : arrondi, 4 : pointillés. */
    public int frame;

    public void setHeight(int wanted) {
        height = Math.max(MIN_HEIGHT, Math.min(MAX_HEIGHT, wanted));
        for (Element e : elements) e.y = Math.min(e.y, height);
    }

    public void draw(Context c, Canvas canvas, int ink, int paper) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(ink);
        p.setStyle(Paint.Style.STROKE);
        if (frame > 0) {
            p.setStrokeWidth(7);
            float r = frame == 3 ? 48 : 0;
            if (frame == 4) p.setPathEffect(new DashPathEffect(new float[]{22, 14}, 0));
            canvas.drawRoundRect(8, 8, WIDTH - 8, height - 8, r, r, p);
            p.setStrokeWidth(2.5f);
            if (frame == 2) canvas.drawRect(22, 22, WIDTH - 22, height - 22, p);
        }
        for (Element e : elements) e.draw(c, canvas, ink, paper);
    }

    /** La page telle qu'elle sortira de l'imprimante. */
    public MonoImage print(Context c, int width) {
        float k = width / (float) WIDTH;
        Bitmap b = Bitmap.createBitmap(width, Math.round(height * k), Bitmap.Config.ARGB_8888);
        b.eraseColor(Color.WHITE);
        Canvas canvas = new Canvas(b);
        canvas.scale(k, k);
        draw(c, canvas, Color.BLACK, Color.WHITE);
        return BlockRenderer.inkFromText(b);
    }

    public String toJson() {
        try {
            JSONArray all = new JSONArray();
            for (Element e : elements) all.put(e.toJson());
            return new JSONObject().put("height", height).put("frame", frame).put("elements", all).toString();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Une création illisible donne une page vide. */
    public static Creation fromJson(String json) {
        Creation c = new Creation();
        try {
            JSONObject o = new JSONObject(json);
            JSONArray all = o.getJSONArray("elements");
            for (int i = 0; i < all.length(); i++) c.elements.add(Element.fromJson(all.getJSONObject(i)));
            c.setHeight(o.getInt("height"));
            c.frame = Math.max(0, Math.min(FRAMES - 1, o.getInt("frame")));
            return c;
        } catch (JSONException e) {
            return new Creation();
        }
    }
}
