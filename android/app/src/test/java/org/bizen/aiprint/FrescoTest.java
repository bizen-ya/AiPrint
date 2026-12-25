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
        return Fresco.draw(Lang.context(), l, slots, Fresco.MIDDLE, name, seed, width);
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

    /** Du plus simple au plus riche ; les grands ont en plus des dessins à compter et une histoire à finir. */
    @Test public void followsTheAge() throws Exception {
        MonoImage middle = draw(4, "Léa", 4, 576, 0, 1);
        for (int age : new int[]{Fresco.YOUNG, Fresco.OLD}) {
            for (int w = 0; w < Fresco.WORLDS.length; w += 2) {
                MonoImage m = Fresco.draw(Lang.context(), Arrays.asList(Fresco.WORLDS[w], Fresco.WORLDS[w + 1]), 4, age, "Léa", w, 576);
                assertTrue(age == Fresco.OLD ? m.width > middle.width : m.width == middle.width);
                save("f-age" + age + "-" + w, m);
            }
        }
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

    /** Fresque dessinée par le serveur : demandée d'une touche, rangée puis imprimée le long du papier. */
    @Test public void drawnByServer() throws Exception {
        final java.io.ByteArrayOutputStream png = new java.io.ByteArrayOutputStream();
        String sample = System.getProperty("fresque", "/absent");
        android.graphics.Bitmap picture = new java.io.File(sample).exists() ? android.graphics.BitmapFactory.decodeFile(sample)
                : android.graphics.Bitmap.createScaledBitmap(org.bizen.aiprint.doc.BlockRenderer.preview(draw(3, "", 5, 576, 0), 0xFF000000), 1536, 384, true);
        android.graphics.Bitmap sheet = android.graphics.Bitmap.createBitmap(1536, 384, android.graphics.Bitmap.Config.ARGB_8888);
        sheet.eraseColor(0xFFFFFFFF);
        new android.graphics.Canvas(sheet).drawBitmap(picture, 0, 0, null);
        sheet.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, png);
        final List<String> calls = new java.util.concurrent.CopyOnWriteArrayList<>();
        com.sun.net.httpserver.HttpServer server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", new com.sun.net.httpserver.HttpHandler() {
            @Override public void handle(com.sun.net.httpserver.HttpExchange x) throws java.io.IOException {
                String path = x.getRequestURI().getPath(), sent = new String(x.getRequestBody().readAllBytes(), "UTF-8");
                if (!sent.isEmpty()) calls.add(sent);
                byte[] body = path.endsWith("/image") ? png.toByteArray()
                        : ("{\"id\":\"a1\",\"state\":\"" + (x.getRequestMethod().equals("POST") ? "waiting" : "done") + "\",\"remaining\":230}").getBytes();
                x.sendResponseHeaders(200, body.length);
                x.getResponseBody().write(body);
                x.close();
            }
        });
        server.start();
        try {
            KidsActivity a = Robolectric.buildActivity(KidsActivity.class).setup().get();
            View root = a.getWindow().getDecorView();
            ScreenTest.tap(ScreenTest.byText(root, "Ma fresque"));
            ScreenTest.settle();
            RuntimeEnvironment.getApplication().getSharedPreferences("aiprint", 0).edit().putInt("kid_age", 2).commit();
            ScreenTest.tap(ScreenTest.byText(root, "les dragons"));
            View ask = ScreenTest.byText(root, "Demander au dessinateur (4 min)");
            assertTrue("grisé sans serveur", ask.getAlpha() < 0.5f);
            ScreenTest.tap(ask);
            assertNotNull(ScreenTest.byVisibleText(root, "Le dessinateur n'est pas branché. Demande à un grand."));
            assertTrue(calls.isEmpty());
            a.getSharedPreferences("service", 0).edit().putString("address", "http://127.0.0.1:" + server.getAddress().getPort()).putString("code", "abcd").commit();
            ScreenTest.tap(ScreenTest.byText(root, "la mer"));
            assertEquals(1, ask.getAlpha(), 0);
            ScreenTest.tap(ask);
            ScreenTest.settle();
            assertTrue(calls.toString(), calls.get(0).contains("\"fresque\"") && calls.get(0).contains("dragons") && calls.get(0).contains("dolphins") && calls.get(0).contains("\"age\":9"));
            ScreenTest.shot("f-serveur-1", a, null);
            for (int i = 0; i < 5; i++) {
                Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1));
                ScreenTest.settle();
            }
            ScreenTest.tap(ScreenTest.byText(root, "Voir"));
            ScreenTest.settle();
            ScreenTest.shot("f-serveur-2", a, null);
            org.bizen.aiprint.kids.Gallery g = new org.bizen.aiprint.kids.Gallery(a, org.bizen.aiprint.kids.Gallery.KIDS);
            String file = g.files().get(0);
            MonoImage flat = g.flat(file, 576), print = g.print(file, 576);
            assertEquals(576, flat.height);
            assertEquals(2304, flat.width);
            assertEquals(576, print.width);
            assertEquals(2304, print.height);
            org.bizen.aiprint.doc.Block b = new org.bizen.aiprint.doc.ImageStore(a).importDrawing(png.toByteArray());
            assertNotNull(b);
            assertNull("dessin effacé", g.print("000000000000001.png", 576));
        } finally {
            server.stop(0);
        }
    }

    @Test public void requestsFitTheServer() {
        for (Fresco.World a : Fresco.WORLDS) for (Fresco.World b : Fresco.WORLDS)
            assertTrue(a.name + b.name, Fresco.request(Arrays.asList(a, b)).length() <= 400);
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
