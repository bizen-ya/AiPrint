package org.bizen.aiprint;

import static org.junit.Assert.*;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.graphics.*;
import android.os.Looper;
import android.view.View;
import java.io.*;
import java.util.*;
import org.bizen.aiprint.doc.BlockRenderer;
import org.bizen.aiprint.kids.*;
import org.bizen.aiprint.printer.MonoImage;
import org.bizen.aiprint.ui.KidsActivity;
import org.bizen.aiprint.ui.MainActivity;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowDialog;

/** Mode enfant : toutes les pages se dessinent, les mots se combinent, un bouton ramène au mode normal. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "fr-w800dp-h1280dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class KidsTest {
    @Before public void language() { Lang.choose(); }

    static int ink(MonoImage m) {
        int n = 0;
        for (byte b : m.data) n += Integer.bitCount(b & 0xFF);
        return n;
    }

    /** Enregistre plusieurs pages côte à côte pour les regarder. */
    static void sheet(String name, MonoImage... pages) throws Exception { sheet(name, 0.5f, pages); }

    static void sheet(String name, float darkest, MonoImage... pages) throws Exception {
        int h = 0;
        for (MonoImage m : pages) {
            assertTrue(name + " presque vide", ink(m) > m.width * m.height / 200);
            assertTrue(name + " trop noir", ink(m) < m.width * m.height * darkest);
            h = Math.max(h, m.height);
        }
        int w = pages[0].width + 30;
        Bitmap b = Bitmap.createBitmap(w * pages.length, h, Bitmap.Config.ARGB_8888);
        b.eraseColor(0xFFBBCCDD);
        Canvas c = new Canvas(b);
        Paint white = new Paint();
        white.setColor(Color.WHITE);
        for (int i = 0; i < pages.length; i++) {
            c.drawRect(i * w, 0, i * w + pages[i].width, pages[i].height, white);
            c.drawBitmap(BlockRenderer.preview(pages[i], Color.BLACK), i * w, 0, null);
        }
        ScreenTest.OUT.mkdirs();
        try (FileOutputStream o = new FileOutputStream(new File(ScreenTest.OUT, name + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }

    @Test public void allPagesDraw() throws Exception {
        KidsArt a = new KidsArt(Lang.context(), 576);
        sheet("e-dessins", a.big("🦖"), a.stickers("🦄"), a.card("🐉", "Dragon"));
        sheet("e-coloriages", a.mandala(1), a.mandala(2), a.mandala(3), a.mandala(4));
        String[] m = Catalog.MAZES[0];
        sheet("e-labyrinthes", a.maze(m[0], m[1], m[2], 0, 1), a.maze(m[0], m[1], m[2], 2, 1), a.maze(m[0], m[1], m[2], 4, 1));
        sheet("e-jeux-ages", a.wordSearch(Catalog.THEMES[0], 5, true), a.memory(Catalog.THEMES[5], 5, 2, 3), a.memory(Catalog.THEMES[5], 5, 4, 5));
        sheet("e-jeux", a.wordSearch(Catalog.THEMES[0], 5), a.memory(Catalog.THEMES[5], 5), a.ticTacToe(), a.dots());
        sheet("e-prenom", a.nameTag("Léa", "🦄"), a.door("Maximilien", "🚀"), a.labels("Léa", "🐱"), a.bookmark(Catalog.THEMES[1], "Léa", 3));
        sheet("e-diplomes", a.diploma("📚", "Champion du rangement", "Léa"), a.diploma("🏆", "Super lecteur", ""), a.rewards(9));
        List<Catalog.Word> who = Arrays.asList(Catalog.WHO[3], Catalog.WHO[0]), with = Arrays.asList(Catalog.WITH[0], Catalog.WITH[5]);
        String s = Catalog.sentence(Lang.context("fr"), who, Catalog.HOW[0], Catalog.WHERE[0], with);
        assertEquals("Un dragon et un chat en pirate, sur la lune, avec un gâteau et une baguette magique", s);
        sheet("e-mots", a.collage(who, Catalog.HOW[0], Catalog.WHERE[0], with, Catalog.sentence(Lang.context(), who, Catalog.HOW[0], Catalog.WHERE[0], with)),
                a.collage(who.subList(0, 1), null, null, new ArrayList<Catalog.Word>(), "Un dragon"));
        // Chaque dessin du catalogue existe dans la police, y compris sur une imprimante plus étroite.
        KidsArt narrow = new KidsArt(Lang.context(), 384);
        for (Catalog.Theme t : Catalog.THEMES) for (Catalog.Drawing d : t.drawings)
            assertTrue(d.name, ink(narrow.big(d.icon)) > 1000);
        for (Catalog.Theme t : Catalog.THEMES) {
            narrow.memory(t, 1, 4, 5);
            narrow.bookmark(t, "", 1);
            if (narrow.hasWordSearch(t)) for (int i = 0; i < 20; i++) narrow.wordSearch(t, i, i % 2 == 0);
        }
        // La description la plus longue reste sous la limite du serveur (400 caractères).
        int max = 0;
        for (Catalog.Word h : Catalog.HOW) for (Catalog.Word p : Catalog.WHERE)
            max = Math.max(max, Catalog.request(Arrays.asList(Catalog.WHO[4], Catalog.WHO[19]), h, p, Arrays.asList(Catalog.WITH[0], Catalog.WITH[5])).length());
        assertTrue("" + max, max < 380);
    }

    /** Un bouton montre le prénom et l'âge, et ouvre de quoi les changer. */
    @Test public void profile() throws Exception { profile("e-profil"); }

    @Test @Config(qualifiers = "fr-w360dp-h640dp-night-xhdpi", fontScale = 1.3f) public void profileSmallScreen() throws Exception { profile("e-profil-petit"); }

    private void profile(String shot) throws Exception {
        // Prénom écrit avant la 0.13.1 : gardé, mais sorti des réglages sauvegardés par Android.
        android.content.SharedPreferences saved = RuntimeEnvironment.getApplication().getSharedPreferences("aiprint", 0);
        saved.edit().putString("kid_name", "Max").commit();
        KidsActivity a = Robolectric.buildActivity(KidsActivity.class).setup().get();
        View root = a.getWindow().getDecorView();
        assertFalse(saved.contains("kid_name"));
        ScreenTest.tap(ScreenTest.byText(root, "M"));
        ScreenTest.settle();
        AlertDialog d = (AlertDialog) ShadowDialog.getLatestDialog();
        View box = d.getWindow().getDecorView();
        ScreenTest.field(box).setText("Léa");
        ScreenTest.tap(ScreenTest.byText(box, "9-12 ans"));
        ScreenTest.shot(shot + "-1", a, d);
        ScreenTest.tap(d.getButton(AlertDialog.BUTTON_POSITIVE));
        ScreenTest.settle();
        assertNotNull(ScreenTest.byVisibleText(root, "L"));
        assertFalse(saved.contains("kid_name"));
        assertEquals("Léa", a.getSharedPreferences("enfant", 0).getString("kid_name", ""));
        assertEquals(2, a.getSharedPreferences("aiprint", 0).getInt("kid_age", 1));
        ScreenTest.shot(shot + "-2", a, null);
    }

    @Test public void kidFlow() throws Exception { flow("e-tablette"); }

    @Test @Config(qualifiers = "fr-w360dp-h640dp-night-xhdpi", fontScale = 1.3f) public void smallScreen() throws Exception { flow("e-petit"); }

    private void flow(String prefix) throws Exception {
        MainActivity first = ScreenTest.launch(Robolectric.buildActivity(MainActivity.class));
        ScreenTest.shot(prefix + "-0", first, null);
        ScreenTest.tap(ScreenTest.byText(first.getWindow().getDecorView(), "Mode enfant"));
        assertEquals(KidsActivity.class.getName(), Shadows.shadowOf(first).getNextStartedActivity().getComponent().getClassName());
        KidsActivity a = Robolectric.buildActivity(KidsActivity.class).setup().get();
        View root = a.getWindow().getDecorView();
        ScreenTest.shot(prefix + "-1", a, null);
        tab(root, "Dessins");
        ScreenTest.shot(prefix + "-9", a, null);
        ScreenTest.tap(ScreenTest.byText(root, "Dinosaures"));
        ScreenTest.shot(prefix + "-2", a, null);
        ScreenTest.tap(ScreenTest.byText(root, "Diplodocus"));
        ScreenTest.settle();
        ScreenTest.tap(ScreenTest.byText(root, "Carte"));
        ScreenTest.shot(prefix + "-3", a, null);
        ScreenTest.tap(ScreenTest.byText(root, "Imprimer"));
        assertNotNull(Shadows.shadowOf(a).getLastRequestedPermission());
        a.onBackPressed();
        a.onBackPressed();
        ScreenTest.tap(ScreenTest.byText(root, "Coloriages"));
        ScreenTest.shot(prefix + "-4", a, null);
        a.onBackPressed();
        a.onBackPressed(); // retour au premier onglet
        ScreenTest.tap(ScreenTest.byText(root, "Invente ton dessin"));
        ScreenTest.settle();
        for (String w : new String[]{"une licorne", "un dragon", "un robot"}) ScreenTest.tap(ScreenTest.byText(root, w));
        ScreenTest.shot(prefix + "-8", a, null);
        word(root, R.string.kids_how, "en pirate");
        word(root, R.string.kids_where, "sur la lune");
        word(root, R.string.kids_with, "un gâteau");
        if (Lang.CODE.equals("fr")) assertNotNull(ScreenTest.byText(root, "Un dragon et un robot en pirate, sur la lune, avec un gâteau"));
        ScreenTest.shot(prefix + "-5", a, null);
        ScreenTest.tap(ScreenTest.byText(root, "Dessine-moi !"));
        ScreenTest.shot(prefix + "-6", a, null);
        a.onBackPressed();
        a.onBackPressed();
        tab(root, "Mes dessins");
        ScreenTest.shot(prefix + "-10", a, null);
        tab(root, "Activités");
        ScreenTest.shot(prefix + "-11", a, null);
        ScreenTest.tap(ScreenTest.byText(root, "Mon prénom"));
        ScreenTest.settle();
        ScreenTest.tap(ScreenTest.byText(root, "Étiquette"));
        ScreenTest.settle();
        Dialog d = ShadowDialog.getLatestDialog();
        ScreenTest.field(d.getWindow().getDecorView()).setText("Léa");
        ScreenTest.tap(((AlertDialog) d).getButton(AlertDialog.BUTTON_POSITIVE));
        ScreenTest.shot(prefix + "-7", a, null);
        // Rouvrir l'application ramène au mode enfant ; un bouton suffit pour en sortir.
        MainActivity again = ScreenTest.launch(Robolectric.buildActivity(MainActivity.class));
        assertNotNull(Shadows.shadowOf(again).getNextStartedActivity());
        a.onBackPressed();
        a.onBackPressed();
        assertFalse(a.isFinishing());
        ScreenTest.tap(ScreenTest.byVisibleText(root, "Mode normal"));
        assertTrue(a.isFinishing());
        assertFalse(a.getSharedPreferences("aiprint", 0).getBoolean("kids", true));
    }

    private static void tab(View root, String name) throws Exception {
        ScreenTest.tap(ScreenTest.byText(root, name));
        ScreenTest.settle();
    }

    /** Passe à la question voulue, puis choisit un mot. */
    private static void word(View root, int question, String word) throws Exception {
        ScreenTest.tap(ScreenTest.byText(root, Lang.context("fr").getString(question).replaceAll(" *\\(.*", "")));
        ScreenTest.settle();
        ScreenTest.tap(ScreenTest.byText(root, word));
    }

    private static void take(KidsActivity a, Bitmap photo) throws Exception {
        View root = a.getWindow().getDecorView();
        ScreenTest.tap(ScreenTest.byText(ShadowDialog.getLatestDialog().getWindow().getDecorView(), "Prendre une photo"));
        org.robolectric.shadows.ShadowActivity.IntentForResult asked = Shadows.shadowOf(a).getNextStartedActivityForResult();
        assertEquals("android.media.action.IMAGE_CAPTURE", asked.intent.getAction());
        File file = new File(a.getCacheDir(), "photo.jpg");
        try (FileOutputStream o = new FileOutputStream(file)) {
            if (photo != null) photo.compress(Bitmap.CompressFormat.JPEG, 90, o);
        }
        Shadows.shadowOf(a).receiveResult(asked.intent, Activity.RESULT_OK, null);
        for (int i = 0; i < 20 && file.exists(); i++) ScreenTest.settle();
        ScreenTest.settle();
        assertFalse(file.exists());
    }

    /** Une vraie photo s'imprime sans serveur : prise ou choisie, avec ou sans cadre. */
    @Test public void photoPrints() throws Exception { photo("e-maphoto"); }

    @Test @Config(qualifiers = "fr-w360dp-h640dp-night-xhdpi", fontScale = 1.3f) public void photoOnSmallScreen() throws Exception { photo("e-maphoto-petit"); }

    private void photo(String prefix) throws Exception {
        KidsActivity a = Robolectric.buildActivity(KidsActivity.class).setup().get();
        View root = a.getWindow().getDecorView();
        ScreenTest.tap(ScreenTest.byText(root, "Ma photo"));
        ScreenTest.shot(prefix + "-1", a, ShadowDialog.getLatestDialog());
        take(a, ScreenTest.scene());
        ScreenTest.shot(prefix + "-2", a, null);
        ScreenTest.tap(ScreenTest.byText(root, "Étoiles"));
        ScreenTest.shot(prefix + "-3", a, null);
        ScreenTest.tap(ScreenTest.byText(root, "Imprimer"));
        assertNotNull(Shadows.shadowOf(a).getLastRequestedPermission());
        // Une autre photo, depuis la galerie, remplace la première et garde le cadre.
        ScreenTest.tap(described(root, "Une autre photo"));
        ScreenTest.settle();
        ScreenTest.tap(ScreenTest.byText(ShadowDialog.getLatestDialog().getWindow().getDecorView(), "Choisir une photo"));
        org.robolectric.shadows.ShadowActivity.IntentForResult asked = Shadows.shadowOf(a).getNextStartedActivityForResult();
        assertEquals("android.intent.action.OPEN_DOCUMENT", asked.intent.getAction());
        Shadows.shadowOf(a).receiveResult(asked.intent, Activity.RESULT_CANCELED, null);
        ScreenTest.settle();
        assertNotNull(ScreenTest.byText(root, "Imprimer"));
        // Un fichier illisible est signalé, la photo précédente reste.
        ScreenTest.tap(described(root, "Une autre photo"));
        ScreenTest.settle();
        take(a, null);
        assertNotNull(ScreenTest.byText(root, "Ce fichier n'a pas pu être ouvert."));
        ScreenTest.tap(described(root, "Une autre photo"));
        ScreenTest.settle();
        take(a, ScreenTest.scene());
        a.onBackPressed();
        assertNotNull(ScreenTest.byText(root, "Invente ton dessin"));
    }

    @Test public void photoFrames() throws Exception {
        KidsArt a = new KidsArt(Lang.context(), 576);
        Bitmap wide = ScreenTest.scene(), tall = Bitmap.createBitmap(wide, 300, 0, 360, 600), endless = Bitmap.createBitmap(wide, 400, 0, 100, 600);
        sheet("e-cadres", 0.65f, a.photo(wide, 0, ""), a.photo(wide, 1, "Léa · 30 décembre 2026"), a.photo(wide, 2, ""),
                a.photo(tall, 0, ""), a.photo(tall, 1, "30 décembre 2026"), a.photo(tall, 2, ""));
        assertEquals(1152, a.photo(endless, 0, "").height);
        for (int f = 0; f < 3; f++) assertEquals(384, new KidsArt(Lang.context(), 384).photo(tall, f, "x").width);
        // Une photo unie et sombre reste grise, sans devenir noire ni faire ressortir du grain.
        int[] flat = new int[1000];
        Arrays.fill(flat, 60);
        org.bizen.aiprint.printer.Dither.levels(flat);
        assertTrue("" + flat[0], flat[0] > 60 && flat[0] < 200);
        int[] dull = new int[1000];
        for (int i = 0; i < 1000; i++) dull[i] = 70 + i * 120 / 1000;
        org.bizen.aiprint.printer.Dither.levels(dull);
        assertTrue(dull[0] < 10 && dull[999] > 245);
    }

    /** Une photo verticale part en JPEG carré, sans rester sur l'appareil. */
    @Test public void photoBecomesCharacter() throws Exception {
        final java.util.concurrent.atomic.AtomicReference<byte[]> sent = new java.util.concurrent.atomic.AtomicReference<>();
        final StringBuffer calls = new StringBuffer();
        com.sun.net.httpserver.HttpServer server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", new com.sun.net.httpserver.HttpHandler() {
            @Override public void handle(com.sun.net.httpserver.HttpExchange x) throws IOException {
                byte[] in = x.getRequestBody().readAllBytes();
                if (x.getRequestMethod().equals("POST")) sent.set(in);
                calls.append(x.getRequestURI()).append(' ').append(x.getRequestHeaders().getFirst("Content-Type")).append('\n');
                byte[] body = "{\"id\":\"a1\",\"state\":\"running\",\"remaining\":130}".getBytes();
                x.sendResponseHeaders(202, body.length);
                x.getResponseBody().write(body);
                x.close();
            }
        });
        server.start();
        try {
            android.app.Application app = RuntimeEnvironment.getApplication();
            app.getSharedPreferences("service", 0).edit().putString("address", "http://127.0.0.1:" + server.getAddress().getPort()).putString("code", "abcd").commit();
            KidsActivity a = Robolectric.buildActivity(KidsActivity.class).setup().get();
            View root = a.getWindow().getDecorView();
            ScreenTest.tap(ScreenTest.byText(root, "Deviens un personnage"));
            ScreenTest.settle();
            AlertDialog d = (AlertDialog) ShadowDialog.getLatestDialog();
            ScreenTest.tap(ScreenTest.byText(d.getWindow().getDecorView(), "Pirate"));
            ScreenTest.shot("e-photo-1", a, d);
            ScreenTest.tap(d.getButton(AlertDialog.BUTTON_POSITIVE));
            ScreenTest.settle();
            org.robolectric.shadows.ShadowActivity.IntentForResult asked = Shadows.shadowOf(a).getNextStartedActivityForResult();
            assertEquals("android.media.action.IMAGE_CAPTURE", asked.intent.getAction());
            Bitmap photo = Bitmap.createBitmap(1200, 1600, Bitmap.Config.ARGB_8888);
            photo.eraseColor(0xFF336699);
            File file = new File(app.getCacheDir(), "photo.jpg");
            try (FileOutputStream o = new FileOutputStream(file)) { photo.compress(Bitmap.CompressFormat.JPEG, 90, o); }
            Shadows.shadowOf(a).receiveResult(asked.intent, Activity.RESULT_OK, null);
            for (int i = 0; i < 20 && sent.get() == null; i++) ScreenTest.settle();
            Bitmap got = BitmapFactory.decodeByteArray(sent.get(), 0, sent.get().length);
            assertEquals(768, got.getWidth());
            assertEquals(768, got.getHeight());
            assertEquals((byte) 0xD8, sent.get()[1]);
            assertTrue(sent.get().length < 1000 * 1000);
            assertTrue(calls.toString(), calls.toString().contains("/api/characters?style=pirate image/jpeg"));
            assertFalse(file.exists());
            ScreenTest.shot("e-photo-2", a, null);
        } finally {
            server.stop(0);
        }
    }

    static View described(View v, String s) {
        for (String t : Lang.of(s)) {
            View r = exactlyDescribed(v, t);
            if (r != null) return r;
        }
        return null;
    }

    private static View exactlyDescribed(View v, String s) {
        if (s.contentEquals(String.valueOf(v.getContentDescription()))) return v;
        if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) {
            View r = exactlyDescribed(((android.view.ViewGroup) v).getChildAt(i), s);
            if (r != null) return r;
        }
        return null;
    }

    /** Les mots partent au serveur en anglais, dans un style du mode enfant ; le dessin rejoint « Mes dessins ». */
    @Test public void wordsReachTheServer() throws Exception {
        final StringBuffer sent = new StringBuffer();
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        File sample = new File(System.getProperty("vignette", "/absent"));
        (sample.exists() ? BitmapFactory.decodeFile(sample.getPath()) : ScreenTest.scene()).compress(Bitmap.CompressFormat.PNG, 100, png);
        final byte[] image = png.toByteArray();
        com.sun.net.httpserver.HttpServer server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", new com.sun.net.httpserver.HttpHandler() {
            int polls;
            @Override public void handle(com.sun.net.httpserver.HttpExchange x) throws IOException {
                sent.append(new String(x.getRequestBody().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
                byte[] body = x.getRequestURI().getPath().endsWith("/image") ? image
                        : x.getRequestMethod().equals("DELETE") ? new byte[0]
                        : (polls++ < 1 ? "{\"id\":\"a1\",\"state\":\"running\",\"remaining\":130}" : "{\"id\":\"a1\",\"state\":\"done\"}").getBytes();
                x.sendResponseHeaders(200, body.length == 0 ? -1 : body.length);
                x.getResponseBody().write(body);
                x.close();
            }
        });
        server.start();
        try {
            RuntimeEnvironment.getApplication().getSharedPreferences("service", 0).edit()
                    .putString("address", "http://127.0.0.1:" + server.getAddress().getPort()).putString("code", "abcd").commit();
            KidsActivity a = Robolectric.buildActivity(KidsActivity.class).setup().get();
            View root = a.getWindow().getDecorView();
            ScreenTest.tap(ScreenTest.byText(root, "Invente ton dessin"));
            ScreenTest.settle();
            ScreenTest.tap(ScreenTest.byText(root, "un dragon"));
            word(root, R.string.kids_how, "en pirate");
            ScreenTest.tap(ScreenTest.byText(root, "Dessine-moi !"));
            ScreenTest.shot("e-ia-1", a, null);
            for (int i = 0; i < 20 && ScreenTest.byVisibleText(root, "Voir") == null; i++) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1));
                ScreenTest.settle();
            }
            assertTrue(sent.toString(), sent.toString().contains("a friendly little dragon dressed as a pirate"));
            assertTrue(sent.toString(), sent.toString().contains("\"coloriage\""));
            ScreenTest.tap(ScreenTest.byVisibleText(root, "Voir"));
            ScreenTest.shot("e-ia-2", a, null);
            a.onBackPressed();
            a.onBackPressed();
            assertNotNull(ScreenTest.byText(root, "Mes dessins"));
        } finally {
            server.stop(0);
        }
    }
}
