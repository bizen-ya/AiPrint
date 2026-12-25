package org.bizen.aiprint.creation;

import android.content.Context;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bizen.aiprint.R;

/** Toutes les icônes embarquées, par catégorie, avec leurs noms dans la langue affichée pour la recherche. */
public final class IconIndex {
    public static final class Entry {
        public final String icon, name;
        final int group;
        final String words;

        Entry(String line) {
            String[] f = line.split("\t", -1);
            group = Integer.parseInt(f[0]);
            icon = f[1];
            name = f[2];
            words = " " + plain(f[2] + " " + f[3]);
        }
    }

    private static List<Entry> all;
    private static String loaded;

    private IconIndex() {}

    private static synchronized List<Entry> all(Context c) {
        String language = c.getString(R.string.language_code);
        if (language.equals(loaded)) return all;
        List<Entry> l = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getAssets().open("icones/" + language + ".txt"), StandardCharsets.UTF_8))) {
            for (String line = r.readLine(); line != null; line = r.readLine()) if (!line.isEmpty()) l.add(new Entry(line));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        all = l;
        loaded = language;
        return l;
    }

    public static List<Entry> group(Context c, int group) {
        List<Entry> found = new ArrayList<>();
        for (Entry e : all(c)) if (e.group == group) found.add(e);
        return found;
    }

    /** Icônes dont le nom ou un mot-clé commence par chacun des mots tapés, sans tenir compte des accents. */
    public static List<Entry> search(Context c, String typed) {
        String[] wanted = plain(typed).trim().split(" +");
        List<Entry> found = new ArrayList<>();
        for (Entry e : all(c)) {
            boolean ok = true;
            for (String w : wanted) ok &= e.words.contains(" " + w);
            if (ok) found.add(e);
        }
        return found;
    }

    static String plain(String s) {
        return Normalizer.normalize(s.toLowerCase(Locale.ROOT).replace("œ", "oe").replace("ß", "ss"), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").replaceAll("[^a-z0-9]+", " ");
    }
}
