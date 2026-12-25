package org.bizen.aiprint.ui;

import android.content.Context;
import android.content.res.Configuration;
import java.util.Locale;

/** Langue choisie à la main, pour ce qui s'affiche hors d'un écran de l'application. */
public final class Languages {
    private Languages() {}

    public static Context localized(Context c) {
        String chosen = new Prefs(c).language();
        if (chosen == null) return c;
        Configuration k = new Configuration(c.getResources().getConfiguration());
        k.setLocale(Locale.forLanguageTag(chosen));
        return c.createConfigurationContext(k);
    }
}
