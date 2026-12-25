package org.bizen.aiprint.creation;

import android.content.Context;
import android.graphics.Typeface;
import java.util.HashMap;
import java.util.Map;
import org.bizen.aiprint.kids.KidsArt;

/** Polices décoratives embarquées (assets/polices, préparées par tools/police.py). */
public final class Fonts {
    /** Dans l'ordre d'affichage. Ces noms sont enregistrés dans les créations : ne pas les renommer. */
    public static final String[] IDS = {"pacifico", "lobster", "bangers", "luckiestguy", "chewy", "bowlbyone",
            "caveatbrush", "permanentmarker", "indieflower", "amaticsc", "greatvibes", "shrikhand", "abrilfatface",
            "limelight", "monoton", "bungeeshade", "audiowide", "fasterone", "pressstart2p", "specialelite", "rye",
            "uncialantiqua", "creepster", "mountainsofchristmas"};

    private static final Map<String, Typeface> LOADED = new HashMap<>();

    private Fonts() {}

    /** La police demandée, ou la première si elle n'existe plus. */
    public static synchronized Typeface get(Context c, String id) {
        Typeface t = LOADED.get(id);
        if (t != null) return t;
        String known = IDS[0];
        for (String i : IDS) if (i.equals(id)) known = i;
        t = Typeface.createFromAsset(c.getAssets(), "polices/" + known + ".ttf");
        LOADED.put(id, t);
        return t;
    }

    static Typeface icons(Context c) { return KidsArt.iconFont(c); }
}
