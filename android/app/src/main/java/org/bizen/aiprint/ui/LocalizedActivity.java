package org.bizen.aiprint.ui;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import java.util.Locale;

/** Écran affiché dans la langue choisie à la main, sinon dans celle de l'appareil. */
abstract class LocalizedActivity extends Activity {
    /** Langues traduites. Toute autre langue d'appareil donne l'anglais (res/values). */
    static final String[] LANGUAGES = {"fr", "en", "de", "es", "it"};
    static final String[] LANGUAGE_NAMES = {"Français", "English", "Deutsch", "Español", "Italiano"};

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        String chosen = new Prefs(base).language();
        if (chosen == null) return;
        Configuration c = new Configuration();
        c.fontScale = 0; // ne remplace que la langue, pas la taille du texte
        c.setLocale(Locale.forLanguageTag(chosen));
        applyOverrideConfiguration(c);
    }
}
