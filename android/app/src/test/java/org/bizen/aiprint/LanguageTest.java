package org.bizen.aiprint;

import static org.junit.Assert.*;

import android.app.AlertDialog;
import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import org.bizen.aiprint.creation.IconIndex;
import org.bizen.aiprint.kids.*;
import org.bizen.aiprint.ui.MainActivity;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowDialog;

/** Langue de l'appareil, choix manuel, et traductions complètes. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "fr-w800dp-h1280dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class LanguageTest {
    static final String[] ALL = {"fr", "en", "de", "es", "it"};

    private static String button() throws Exception {
        MainActivity a = ScreenTest.launch(Robolectric.buildActivity(MainActivity.class));
        return a.getString(R.string.kids_title);
    }

    @Test @Config(qualifiers = "de-rAT") public void followsDevice() throws Exception { assertEquals(Lang.context("de").getString(R.string.kids_title), button()); }

    @Test @Config(qualifiers = "pt-rBR") public void otherLanguageGivesEnglish() throws Exception {
        assertEquals(Lang.context("en").getString(R.string.kids_title), button());
    }

    @Test public void manualChoice() throws Exception {
        org.robolectric.android.controller.ActivityController<MainActivity> ctl = Robolectric.buildActivity(MainActivity.class);
        MainActivity a = ScreenTest.launch(ctl);
        android.content.res.Configuration before = a.getResources().getConfiguration();
        assertEquals("fr", a.getString(R.string.language_code));
        java.lang.reflect.Method m = MainActivity.class.getDeclaredMethod("chooseLanguage");
        m.setAccessible(true);
        m.invoke(a);
        AlertDialog d = (AlertDialog) ShadowDialog.getLatestDialog();
        ScreenTest.shot("l-choix", a, d);
        assertEquals("Español", d.getListView().getAdapter().getItem(4));
        d.getListView().performItemClick(null, 4, 4);
        ScreenTest.settle();
        a = ScreenTest.launch(Robolectric.buildActivity(MainActivity.class));
        assertEquals("es", a.getString(R.string.language_code));
        android.content.res.Configuration after = a.getResources().getConfiguration();
        assertEquals(before.fontScale, after.fontScale, 0);
        assertEquals(before.screenWidthDp, after.screenWidthDp);
        assertEquals(before.orientation, after.orientation);
        m.invoke(a);
        ((AlertDialog) ShadowDialog.getLatestDialog()).getListView().performItemClick(null, 0, 0);
        ScreenTest.settle();
        assertEquals("fr", ScreenTest.launch(Robolectric.buildActivity(MainActivity.class)).getString(R.string.language_code));
    }

    private static List<String> holes(String s) {
        List<String> l = new ArrayList<>();
        Matcher m = Pattern.compile("%(\\d\\$[sd]|%)").matcher(s);
        while (m.find()) l.add(m.group());
        Collections.sort(l);
        return l;
    }

    @Test public void everythingIsTranslated() throws Exception {
        Map<String, String> french = Lang.strings(Lang.context("fr"));
        for (String l : ALL) {
            Context c = Lang.context(l);
            assertEquals(l, c.getString(R.string.language_code));
            for (Map.Entry<String, String> e : Lang.strings(c).entrySet()) assertEquals(l + " " + e.getKey(), holes(french.get(e.getKey())), holes(e.getValue()));
            assertEquals(6, c.getResources().getStringArray(R.array.page_praise).length);
            for (int g = 0, n = 0; g < 8; g++) {
                n += IconIndex.group(c, g).size();
                if (g == 7) assertEquals(1366, n);
            }
        }
        Set<String> keys = new HashSet<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(RuntimeEnvironment.getApplication().getAssets().open("enfant.tsv"), StandardCharsets.UTF_8))) {
            assertEquals(String.join("\t", ALL), r.readLine());
            for (String s = r.readLine(); s != null; s = r.readLine()) {
                String[] f = s.split("\t");
                assertEquals(s, 5, f.length);
                for (String x : f) assertEquals(s, x.trim(), x);
                assertTrue(s, keys.add(f[0]));
            }
        }
        List<String> used = new ArrayList<>();
        for (Catalog.Theme t : Catalog.THEMES) {
            used.add(t.name);
            for (Catalog.Drawing d : t.drawings) used.add(d.name);
        }
        for (Catalog.Drawing d : Catalog.DIPLOMAS) used.add(d.name);
        for (String[] m : Catalog.MAZES) used.add(m[2]);
        for (Catalog.Word[] k : new Catalog.Word[][]{Catalog.WHO, Catalog.HOW, Catalog.WHERE, Catalog.WITH}) for (Catalog.Word w : k) used.add(w.french);
        for (org.bizen.aiprint.kids.Fresco.World w : org.bizen.aiprint.kids.Fresco.WORLDS) used.add(w.name);
        for (String s : used) assertTrue("à traduire dans enfant.tsv : " + s, keys.contains(s));
    }

    @Test public void wordsAndSearches() throws Exception {
        String[] sentences = {"Un dragon en pirate, sur la lune, avec un gâteau et une guitare", "A dragon as a pirate, on the moon, with a cake and a guitar",
                "Ein Drache als Pirat, auf dem Mond, mit einer Torte und einer Gitarre", "Un dragón de pirata, en la luna, con una tarta y una guitarra",
                "Un drago da pirata, sulla luna, con una torta e una chitarra"};
        String[] search = {"coeur", "heart", "herz", "corazon", "cuore"};
        for (int i = 0; i < ALL.length; i++) {
            Context c = Lang.context(ALL[i]);
            assertEquals(sentences[i], Catalog.sentence(c, Collections.singletonList(word(Catalog.WHO, "un dragon")), word(Catalog.HOW, "en pirate"),
                    word(Catalog.WHERE, "sur la lune"), Arrays.asList(word(Catalog.WITH, "un gâteau"), word(Catalog.WITH, "une guitare"))));
            assertTrue(ALL[i], IconIndex.search(c, search[i]).size() > 10);
            KidsArt a = new KidsArt(c, 576);
            int n = 0;
            for (Catalog.Theme t : Catalog.THEMES) if (a.hasWordSearch(t)) n++;
            assertTrue(ALL[i] + " : " + n + " thèmes de mots mêlés", n >= 10);
        }
    }

    private static Catalog.Word word(Catalog.Word[] from, String french) {
        for (Catalog.Word w : from) if (w.french.equals(french)) return w;
        throw new AssertionError(french);
    }
}
