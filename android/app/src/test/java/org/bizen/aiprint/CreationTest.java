package org.bizen.aiprint;

import static org.junit.Assert.*;

import android.app.Dialog;
import android.content.Intent;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.bizen.aiprint.creation.*;
import org.bizen.aiprint.kids.Names;
import org.bizen.aiprint.printer.MonoImage;
import org.bizen.aiprint.ui.CreationActivity;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowDialog;

/** Mode créatif : ajouter, déplacer, agrandir, annuler, enregistrer, imprimer. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "fr-w800dp-h1280dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class CreationTest {
    @Before public void language() { Lang.choose(); }

    static Creation saved(CreationActivity a) { return Creation.fromJson(a.getSharedPreferences("aiprint", 0).getString("creation", "")); }

    static void touch(View v, int action, float... xy) {
        int n = xy.length / 2;
        MotionEvent.PointerProperties[] p = new MotionEvent.PointerProperties[n];
        MotionEvent.PointerCoords[] c = new MotionEvent.PointerCoords[n];
        for (int i = 0; i < n; i++) {
            p[i] = new MotionEvent.PointerProperties();
            p[i].id = i;
            c[i] = new MotionEvent.PointerCoords();
            c[i].x = xy[2 * i];
            c[i].y = xy[2 * i + 1];
        }
        v.dispatchTouchEvent(MotionEvent.obtain(0, SystemClock.uptimeMillis(), action, n, p, c, 0, 0, 1, 1, 0, 0, 0, 0));
    }

    static <T extends View> T find(View v, Class<T> type) {
        if (type.isInstance(v)) return type.cast(v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
            T r = find(((ViewGroup) v).getChildAt(i), type);
            if (r != null) return r;
        }
        return null;
    }

    @Test public void tablet() throws Exception { flow("c-tablette"); }

    @Test @Config(qualifiers = "fr-w360dp-h640dp-night-xhdpi", fontScale = 1.3f) public void phone() throws Exception { flow("c-petit"); }

    private void flow(String prefix) throws Exception {
        ActivityController<CreationActivity> ctl = Robolectric.buildActivity(CreationActivity.class).setup();
        CreationActivity a = ctl.get();
        View root = a.getWindow().getDecorView();
        ScreenTest.settle();
        View page = KidsTest.described(root, "Création");
        // Une icône, trouvée par la recherche.
        ScreenTest.tap(ScreenTest.byText(root, "Icônes"));
        ScreenTest.settle();
        Dialog d = ShadowDialog.getLatestDialog();
        ScreenTest.shot(prefix + "-1", a, d);
        ScreenTest.field(d.getWindow().getDecorView()).setText(Names.of(Lang.context(), "Licorne"));
        ScreenTest.settle();
        GridView grid = find(d.getWindow().getDecorView(), GridView.class);
        assertEquals("🦄", ((IconIndex.Entry) grid.getAdapter().getItem(0)).icon);
        grid.performItemClick(grid.getChildAt(0), 0, 0);
        ScreenTest.settle();
        ctl.pause();
        Element icon = saved(a).elements.get(0);
        ctl.resume();
        assertEquals(200, icon.size, 0.01);
        // Un doigt la déplace vers le haut, deux doigts l'agrandissent et la tournent.
        float cx = page.getWidth() / 2f, scale = scale(page, 576), cy = page.getHeight() / 2f + (icon.y - 288) * scale;
        touch(page, MotionEvent.ACTION_DOWN, cx, cy);
        touch(page, MotionEvent.ACTION_MOVE, cx + 2, cy + 60 * scale);
        touch(page, MotionEvent.ACTION_UP, cx + 2, cy + 60 * scale);
        ctl.pause();
        Element up = saved(a).elements.get(0);
        ctl.resume();
        assertEquals(icon.y + 60, up.y, 1);
        assertEquals("centrée", 288, up.x, 0.01);
        cy += 60 * scale;
        touch(page, MotionEvent.ACTION_DOWN, cx - 50 * scale, cy);
        touch(page, MotionEvent.ACTION_POINTER_DOWN | 1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT, cx - 50 * scale, cy, cx + 50 * scale, cy);
        touch(page, MotionEvent.ACTION_MOVE, cx, cy - 75 * scale, cx, cy + 75 * scale);
        touch(page, MotionEvent.ACTION_POINTER_UP | 1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT, cx, cy - 75 * scale, cx, cy + 75 * scale);
        touch(page, MotionEvent.ACTION_UP, cx, cy - 75 * scale);
        ctl.pause();
        Element big = saved(a).elements.get(0);
        ctl.resume();
        assertEquals(300, big.size, 2);
        assertEquals(90, big.angle, 0.01);
        ScreenTest.tap(KidsTest.described(root, "Annuler la dernière action"));
        ctl.pause();
        assertEquals(200, saved(a).elements.get(0).size, 0.01);
        ctl.resume();
        // Un texte, avec une autre police.
        ScreenTest.tap(ScreenTest.byText(root, "Texte"));
        ScreenTest.settle();
        d = ShadowDialog.getLatestDialog();
        ScreenTest.field(d.getWindow().getDecorView()).setText("Joyeux Noël Léa");
        ListView fonts = find(d.getWindow().getDecorView(), ListView.class);
        fonts.performItemClick(null, 1, 1);
        ScreenTest.shot(prefix + "-2", a, d);
        ScreenTest.tap(ScreenTest.byText(d.getWindow().getDecorView(), "OK"));
        ScreenTest.tap(ScreenTest.byText(root, "Cadre"));
        ScreenTest.tap(KidsTest.described(root, "Plein, contour ou fond noir"));
        ScreenTest.shot(prefix + "-3", a, null);
        ctl.pause();
        Creation c = saved(a);
        ctl.resume();
        assertEquals(2, c.elements.size());
        assertEquals("lobster", c.elements.get(1).font);
        assertEquals(1, c.elements.get(1).style);
        assertEquals(1, c.frame);
        assertEquals(c.toJson(), Creation.fromJson(c.toJson()).toJson());
        ScreenTest.tap(ScreenTest.byText(root, "Imprimer"));
        assertNotNull(Shadows.shadowOf(a).getLastRequestedPermission());
        // Page vidée, puis rétablie.
        ScreenTest.tap(ScreenTest.byText(root, "Nouvelle"));
        assertNotNull(ScreenTest.byVisibleText(root, "Page vidée. La flèche en haut la rétablit."));
        ScreenTest.tap(KidsTest.described(root, "Annuler la dernière action"));
        ctl.pause();
        assertEquals(2, saved(a).elements.size());
    }

    static float scale(View page, float height) {
        float density = page.getResources().getDisplayMetrics().density, margin = 2 * Math.round(20 * density);
        return Math.min(Math.round(480 * density) / 576f, Math.min((page.getWidth() - margin) / 576f, (page.getHeight() - margin) / height));
    }

    @Test public void prints() throws Exception {
        android.content.Context app = RuntimeEnvironment.getApplication();
        Creation c = new Creation();
        c.setHeight(960);
        c.frame = 3;
        Element e = Element.icon("🚀", 288, 250);
        e.size = 330;
        e.angle = 30;
        c.elements.add(e);
        c.elements.add(Element.text("Bravo\nLéa !", "bangers", 288, 560));
        e = Element.text("8 ans", "pacifico", 288, 820);
        e.style = Element.INVERTED;
        c.elements.add(e);
        e = Element.icon("🌟", 90, 90);
        e.size = 90;
        e.style = Element.OUTLINE;
        c.elements.add(e);
        MonoImage page = c.print(app, 576);
        assertEquals(960, page.height);
        Creation all = new Creation();
        all.setHeight(1920);
        for (int i = 0; i < Fonts.IDS.length; i++) {
            e = Element.text("Fée " + Fonts.IDS[i], Fonts.IDS[i], 288, 40 + 78 * i);
            e.size = 44;
            all.elements.add(e);
            RectF b = e.box(app);
            assertTrue(Fonts.IDS[i], b.width() > 60 && b.height() > 20);
        }
        KidsTest.sheet("c-page", page, all.print(app, 576), c.print(app, 384));
        assertTrue(IconIndex.search(app, "cœur").size() > 10);
        assertTrue(IconIndex.search(app, "Étoile").size() > 2);
        assertEquals(0, IconIndex.search(app, "qqqq").size());
        int total = 0;
        for (int g = 0; g < 8; g++) total += IconIndex.group(app, g).size();
        assertTrue("" + total, total > 1300);
        assertEquals(0, Creation.fromJson("abîmé").elements.size());
    }
}
