package org.bizen.aiprint;

import static org.junit.Assert.*;

import android.graphics.Bitmap;
import android.view.View;
import java.io.*;
import java.util.*;
import org.bizen.aiprint.doc.BlockRenderer;
import org.bizen.aiprint.kids.Fresco;
import org.bizen.aiprint.printer.MonoImage;
import org.bizen.aiprint.ui.KidsActivity;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

/** Fresque : nouvelle à chaque tirage, à la largeur du papier, avec un ou deux mots. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "fr-w800dp-h1280dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class FrescoTest {
    @Before public void language() { Lang.choose(); }

    static MonoImage draw(int slots, String name, long seed, int width, int... worlds) {
        List<Fresco.World> l = new ArrayList<>();
        for (int w : worlds) l.add(Fresco.WORLDS[w]);
        return Fresco.draw(Lang.context(), l, slots, name, seed, width);
    }

    static void save(String name, MonoImage m) throws Exception {
        Bitmap b = Bitmap.createBitmap(m.width, m.height, Bitmap.Config.ARGB_8888);
        b.eraseColor(0xFFFFFFFF);
        new android.graphics.Canvas(b).drawBitmap(BlockRenderer.preview(m, 0xFF000000), 0, 0, null);
        ScreenTest.OUT.mkdirs();
        try (FileOutputStream o = new FileOutputStream(new File(ScreenTest.OUT, name + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }

    @Test public void drawsEveryWorld() throws Exception {
        for (int w = 0; w < Fresco.WORLDS.length; w++) {
            MonoImage m = draw(4, w % 2 == 0 ? "Léa" : "", w, 576, w);
            assertEquals(576, m.height);
            assertTrue(Fresco.WORLDS[w].name, KidsTest.ink(m) > 40000 && KidsTest.ink(m) < m.width * m.height / 4);
            save(String.format("f-%02d", w), m);
        }
        save("f-dragons-espace", draw(7, "Léa", 1, 576, 0, 1));
        save("f-mer-foret", draw(7, "Léa", 2, 576, 3, 7));
        save("f-robots-dinos", draw(7, "Maximilien", 3, 576, 12, 2));
        MonoImage narrow = draw(4, "Léa", 1, 384, 3, 1);
        assertEquals(384, narrow.height);
    }

    @Test public void eachOneIsNew() {
        MonoImage a = draw(4, "", 1, 576, 0, 1), again = draw(4, "", 1, 576, 0, 1), other = draw(4, "", 2, 576, 0, 1);
        assertArrayEquals(a.data, again.data);
        assertFalse(Arrays.equals(a.data, other.data));
        MonoImage t = Fresco.turned(a);
        assertEquals(576, t.width);
        assertEquals(a.width, t.height);
        assertEquals(KidsTest.ink(a), KidsTest.ink(t));
        for (int i = 0; i < 500; i++) assertEquals(a.get(i * 3, i), t.get(575 - i, i * 3));
    }

    @Test public void screens() throws Exception { flow("f-tablette"); }

    @Test @Config(qualifiers = "fr-w360dp-h640dp-night-xhdpi", fontScale = 1.3f) public void smallScreen() throws Exception { flow("f-petit"); }

    private void flow(String prefix) throws Exception {
        KidsActivity a = Robolectric.buildActivity(KidsActivity.class).setup().get();
        View root = a.getWindow().getDecorView();
        ScreenTest.shot(prefix + "-0", a, null);
        ScreenTest.tap(ScreenTest.byText(root, "Ma fresque"));
        ScreenTest.settle();
        ScreenTest.tap(ScreenTest.byText(root, "les dragons"));
        ScreenTest.tap(ScreenTest.byText(root, "la mer"));
        ScreenTest.tap(ScreenTest.byText(root, "l'espace")); // un troisième mot remplace le premier
        ScreenTest.shot(prefix + "-1", a, null);
        ScreenTest.tap(ScreenTest.byText(root, "Créer ma fresque"));
        ScreenTest.shot(prefix + "-2", a, null);
        ScreenTest.tap(ScreenTest.byText(root, "Imprimer"));
        assertNotNull(Shadows.shadowOf(a).getLastRequestedPermission());
    }
}
