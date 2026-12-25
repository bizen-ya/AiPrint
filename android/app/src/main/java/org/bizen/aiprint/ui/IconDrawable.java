package org.bizen.aiprint.ui;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import org.bizen.aiprint.kids.KidsArt;

/** Icône dessinée à partir de la police embarquée. */
final class IconDrawable extends Drawable {
    private final Typeface font;
    private final String icon;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Path path = new Path();

    IconDrawable(Typeface font, String icon, int color) {
        this.font = font;
        this.icon = icon;
        paint.setColor(color);
    }

    @Override protected void onBoundsChange(Rect b) { path = KidsArt.iconPath(font, icon, new RectF(b)); }
    @Override public void draw(Canvas c) { c.drawPath(path, paint); }
    @Override public void setAlpha(int a) { paint.setAlpha(a); }
    @Override public void setColorFilter(ColorFilter f) { paint.setColorFilter(f); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
