package org.bizen.aiprint.ui;

import android.content.Context;
import android.content.SharedPreferences;
import org.bizen.aiprint.printer.PrinterCatalog;
import org.bizen.aiprint.printer.PrinterModel;

/** Réglages et ticket en cours, gardés d'une ouverture à l'autre. */
final class Prefs {
    private final SharedPreferences p;
    /** Prénom et page de l'enfant, à part : jamais dans les sauvegardes Android (res/xml). */
    private final SharedPreferences kid;

    Prefs(Context c) {
        p = c.getSharedPreferences("aiprint", Context.MODE_PRIVATE);
        kid = c.getSharedPreferences("enfant", Context.MODE_PRIVATE);
        for (String key : new String[]{"kid_name", "creation_enfant"}) { // rangés avec le reste jusqu'à la 0.13
            if (!p.contains(key)) continue;
            if (kid.contains(key) || kid.edit().putString(key, p.getString(key, "")).commit()) p.edit().remove(key).commit();
        }
    }

    String ticket() { return p.getString("ticket", "[]"); }
    void setTicket(String json) { p.edit().putString("ticket", json).apply(); }

    /** Adresse de l'imprimante choisie, ou null. */
    String printerAddress() { return p.getString("address", null); }

    PrinterModel printerModel() {
        PrinterModel m = PrinterCatalog.byId(p.getString("model", ""));
        return m == null ? PrinterCatalog.defaultModel() : m;
    }

    void setPrinter(String address, PrinterModel model) {
        p.edit().putString("address", address).putString("model", model.id).apply();
    }

    /** Langue choisie à la main (« fr », « en »…), ou null pour suivre l'appareil. */
    String language() { return p.getString("language", null); }
    void setLanguage(String v) { p.edit().putString("language", v).commit(); }

    int feedLines() { return p.getInt("feed", 4); }
    void setFeedLines(int v) { p.edit().putInt("feed", v).apply(); }

    boolean slow() { return p.getBoolean("slow", false); }
    void setSlow(boolean v) { p.edit().putBoolean("slow", v).apply(); }

    /** Page du mode créatif ; l'enfant a la sienne. */
    String creation(boolean child) { return child ? kid.getString("creation_enfant", "") : p.getString("creation", ""); }
    void setCreation(boolean child, String json) { (child ? kid : p).edit().putString(child ? "creation_enfant" : "creation", json).apply(); }

    boolean kidsMode() { return p.getBoolean("kids", false); }
    void setKidsMode(boolean v) { p.edit().putBoolean("kids", v).commit(); }

    /** Tranche d'âge du mode enfant : 0 pour 3 à 5 ans, 1 pour 6 à 8 ans, 2 pour 9 à 12 ans. */
    int kidAge() { return Math.max(0, Math.min(2, p.getInt("kid_age", 1))); }
    void setKidAge(int v) { p.edit().putInt("kid_age", v).apply(); }

    /** Prénom écrit sur les étiquettes et les diplômes. Reste sur l'appareil. */
    String kidName() { return kid.getString("kid_name", ""); }
    void setKidName(String v) { kid.edit().putString("kid_name", v).apply(); }
}
