package org.bizen.aiprint.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;
import org.bizen.aiprint.R;
import org.bizen.aiprint.creation.Creation;
import org.bizen.aiprint.creation.Element;

/** La page en cours de création : on y touche, déplace, agrandit et tourne les éléments. */
final class PageView extends View {
    interface Listener {
        void onSelected(Element e);
        /** Un geste vient de modifier la page. */
        void onEdited();
        /** Un élément déjà choisi a été touché de nouveau. */
        void onOpen(Element e);
    }

    private static final int NONE = 0, MOVE = 1, HANDLE = 2, PINCH = 3;
    private static final float SNAP = 9, SNAP_ANGLE = 4;

    private final Ui ui;
    private final Listener listener;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Creation page = new Creation();
    private Element selected;

    private float scale = 1, left, top;
    private int mode;
    private boolean moved, wasSelected, centered;
    private float downX, downY, startX, startY, startSize, startAngle, startDistance, startDirection;

    PageView(Context c, Listener listener) {
        super(c);
        ui = new Ui(c);
        this.listener = listener;
    }

    void setPage(Creation p) {
        page = p;
        select(null);
    }

    Element selected() { return selected; }

    void select(Element e) {
        selected = e;
        listener.onSelected(e);
        place();
    }

    /** À appeler quand la page a changé. */
    void place() {
        float margin = ui.dp(20);
        scale = Math.max(0.05f, Math.min((getWidth() - 2 * margin) / Creation.WIDTH, (getHeight() - 2 * margin) / page.height));
        scale = Math.min(scale, ui.dp(480) / (float) Creation.WIDTH);
        left = (getWidth() - Creation.WIDTH * scale) / 2;
        top = (getHeight() - page.height * scale) / 2;
        invalidate();
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { place(); }

    @Override protected void onDraw(Canvas c) {
        c.save();
        c.translate(left, top);
        c.scale(scale, scale);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(ui.color(R.color.paper));
        c.drawRect(0, 0, Creation.WIDTH, page.height, paint);
        c.save();
        c.clipRect(0, 0, Creation.WIDTH, page.height); // ce qui dépasse ne s'imprime pas
        page.draw(getContext(), c, ui.color(R.color.ink), ui.color(R.color.paper));
        c.restore();
        if (selected != null) drawSelection(c);
        c.restore();
    }

    private void drawSelection(Canvas c) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(0xFFB84A24); // lisible sur le papier, clair dans les deux thèmes
        paint.setStrokeWidth(ui.dp(1.5f) / scale);
        if (centered && mode == MOVE) c.drawLine(Creation.WIDTH / 2f, 0, Creation.WIDTH / 2f, page.height, paint);
        RectF b = selectionBox();
        c.save();
        c.translate(selected.x, selected.y);
        c.rotate(selected.angle);
        paint.setPathEffect(new DashPathEffect(new float[]{ui.dp(6) / scale, ui.dp(4) / scale}, 0));
        c.drawRect(b, paint);
        paint.setPathEffect(null);
        paint.setStyle(Paint.Style.FILL);
        c.drawCircle(b.right, b.bottom, ui.dp(11) / scale, paint);
        paint.setColor(0xFFFFFFFF);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(ui.dp(2) / scale);
        float a = ui.dp(4) / scale;
        c.drawLine(b.right - a, b.bottom - a, b.right + a, b.bottom + a, paint);
        c.restore();
    }

    private RectF selectionBox() {
        RectF b = selected.box(getContext());
        b.inset(-ui.dp(5) / scale, -ui.dp(5) / scale);
        return b;
    }

    private boolean onHandle(float px, float py) {
        if (selected == null) return false;
        RectF b = selectionBox();
        double a = Math.toRadians(selected.angle);
        double hx = selected.x + b.right * Math.cos(a) - b.bottom * Math.sin(a);
        double hy = selected.y + b.right * Math.sin(a) + b.bottom * Math.cos(a);
        return Math.hypot(px - hx, py - hy) < ui.dp(24) / scale;
    }

    private Element at(float px, float py) {
        for (int pass = 0; pass < 2; pass++) // d'abord précisément, puis avec la largeur d'un doigt
            for (int i = page.elements.size() - 1; i >= 0; i--)
                if (page.elements.get(i).contains(getContext(), px, py, pass * ui.dp(14) / scale)) return page.elements.get(i);
        return null;
    }

    @SuppressWarnings("ClickableViewAccessibility")
    @Override public boolean onTouchEvent(MotionEvent e) {
        float px = (e.getX() - left) / scale, py = (e.getY() - top) / scale;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                moved = false;
                if (onHandle(px, py)) {
                    mode = HANDLE;
                    remember(px, py);
                    measure(px - selected.x, py - selected.y);
                } else {
                    Element hit = at(px, py);
                    wasSelected = hit != null && hit == selected;
                    mode = hit == null ? NONE : MOVE;
                    if (hit != selected) select(hit);
                    if (hit != null) remember(px, py);
                }
                return true;
            case MotionEvent.ACTION_POINTER_DOWN:
                if (selected == null || e.getPointerCount() != 2) return true;
                mode = PINCH;
                remember(middle(e, true), middle(e, false));
                measure((e.getX(1) - e.getX(0)) / scale, (e.getY(1) - e.getY(0)) / scale);
                return true;
            case MotionEvent.ACTION_MOVE:
                move(e, px, py);
                return true;
            case MotionEvent.ACTION_POINTER_UP:
                mode = NONE; // le doigt restant ne doit pas faire sauter l'élément
                return true;
            case MotionEvent.ACTION_UP:
                if (!moved && wasSelected && mode == MOVE) listener.onOpen(selected);
                finish();
                return true;
            case MotionEvent.ACTION_CANCEL:
                finish();
                return true;
            default:
                return false;
        }
    }

    private void finish() {
        mode = NONE;
        wasSelected = false;
        invalidate();
        if (moved) listener.onEdited();
        moved = false;
    }

    private float middle(MotionEvent e, boolean x) {
        return x ? ((e.getX(0) + e.getX(1)) / 2 - left) / scale : ((e.getY(0) + e.getY(1)) / 2 - top) / scale;
    }

    private void remember(float px, float py) {
        downX = px;
        downY = py;
        startX = selected.x;
        startY = selected.y;
        startSize = selected.size;
        startAngle = selected.angle;
    }

    private void measure(float dx, float dy) {
        startDistance = Math.max(1, (float) Math.hypot(dx, dy));
        startDirection = (float) Math.toDegrees(Math.atan2(dy, dx));
    }

    private void move(MotionEvent e, float px, float py) {
        if (mode == NONE || selected == null) return;
        if (mode == PINCH) {
            if (e.getPointerCount() < 2) return;
            px = middle(e, true);
            py = middle(e, false);
        }
        if (!moved && mode != PINCH && Math.hypot(px - downX, py - downY) < ui.dp(6) / scale) return;
        moved = true;
        if (mode != HANDLE) {
            selected.x = Math.max(0, Math.min(Creation.WIDTH, startX + px - downX));
            selected.y = Math.max(0, Math.min(page.height, startY + py - downY));
            centered = Math.abs(selected.x - Creation.WIDTH / 2f) < SNAP;
            if (centered) selected.x = Creation.WIDTH / 2f;
        }
        if (mode != MOVE) {
            float dx = mode == PINCH ? (e.getX(1) - e.getX(0)) / scale : px - selected.x;
            float dy = mode == PINCH ? (e.getY(1) - e.getY(0)) / scale : py - selected.y;
            selected.resize(startSize * (float) Math.hypot(dx, dy) / startDistance);
            float angle = startAngle + (float) Math.toDegrees(Math.atan2(dy, dx)) - startDirection;
            float right = Math.round(angle / 45) * 45f;
            selected.angle = (Math.abs(angle - right) < SNAP_ANGLE ? right : angle) % 360;
        }
        invalidate();
    }
}
