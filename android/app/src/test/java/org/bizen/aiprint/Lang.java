package org.bizen.aiprint;

import android.content.Context;
import android.content.res.Configuration;
import java.lang.reflect.Field;
import java.util.*;
import java.util.regex.*;
import org.bizen.aiprint.kids.Names;
import org.robolectric.RuntimeEnvironment;

/** Joue les tests, écrits avec les textes français, dans la langue de la propriété « langue ». */
final class Lang {
    static final String CODE = System.getProperty("langue", "fr");
    private static Map<String, String> french;

    private Lang() {}

    static Context context(String language) {
        Context app = RuntimeEnvironment.getApplication();
        Configuration c = new Configuration(app.getResources().getConfiguration());
        c.setLocale(Locale.forLanguageTag(language));
        return app.createConfigurationContext(c);
    }

    static Context context() { return context(CODE); }

    /** Comme un choix fait à la main dans le menu. */
    static void choose() {
        if (!CODE.equals("fr")) RuntimeEnvironment.getApplication().getSharedPreferences("aiprint", 0).edit().putString("language", CODE).commit();
    }

    static Map<String, String> strings(Context c) throws ReflectiveOperationException {
        Map<String, String> m = new TreeMap<>();
        for (Field f : R.string.class.getFields()) m.put(f.getName(), c.getResources().getText(f.getInt(null)).toString());
        return m;
    }

    /** Traductions possibles d'un texte français affiché, valeurs insérées comprises. */
    static Set<String> of(String s) {
        Set<String> out = new LinkedHashSet<>();
        if (CODE.equals("fr")) return Collections.singleton(s);
        try {
            if (french == null) french = strings(context("fr"));
            Map<String, String> other = strings(context());
            for (Map.Entry<String, String> e : french.entrySet()) {
                if (e.getValue().equals(s)) { out.add(other.get(e.getKey())); continue; }
                if (!e.getValue().contains("%1$")) continue;
                Matcher m = Pattern.compile("\\Q" + e.getValue().replaceAll("%\\d\\$[sd]", "\\\\E(.+)\\\\Q").replace("%%", "%") + "\\E", Pattern.DOTALL).matcher(s);
                if (!m.matches()) continue;
                Object[] args = new Object[m.groupCount()];
                for (int i = 0; i < args.length; i++) args[i] = m.group(i + 1);
                out.add(String.format(other.get(e.getKey()).replaceAll("(%\\d\\$)d", "$1s"), args));
            }
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
        String name = Names.of(context(), s);
        if (!name.equals(s) || out.isEmpty()) out.add(name);
        return out;
    }
}
