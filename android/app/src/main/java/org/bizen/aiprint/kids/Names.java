package org.bizen.aiprint.kids;

import android.content.Context;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import org.bizen.aiprint.R;

/** Traduit les textes de Catalog, dont le français sert de clé (assets/enfant.tsv, une colonne par langue). */
public final class Names {
    private static Map<String, String> names;
    private static String loaded;

    private Names() {}

    public static synchronized String of(Context c, String french) {
        String language = c.getString(R.string.language_code);
        if (!language.equals(loaded)) load(c, language);
        String s = names.get(french);
        return s == null ? french : s;
    }

    private static void load(Context c, String language) {
        names = new HashMap<>();
        loaded = language;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getAssets().open("enfant.tsv"), StandardCharsets.UTF_8))) {
            int column = Arrays.asList(r.readLine().split("\t")).indexOf(language);
            for (String line = r.readLine(); line != null; line = r.readLine()) {
                String[] f = line.split("\t");
                names.put(f[0], f[column]);
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
