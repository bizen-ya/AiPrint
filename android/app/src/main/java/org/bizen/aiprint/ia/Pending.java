package org.bizen.aiprint.ia;

import android.content.Context;
import android.content.SharedPreferences;
import org.bizen.aiprint.R;
import org.bizen.aiprint.ia.DrawingClient.DrawingException;
import org.bizen.aiprint.kids.Gallery;

/**
 * La demande en cours d'un mode, gardée même si l'application se ferme. L'écran ouvert et la tâche de fond
 * passent tous deux par {@link #fetch} : l'image rejoint la galerie avant d'être effacée du serveur.
 */
public final class Pending {
    /** Mode normal, puis mode enfant. */
    public static final String NORMAL = "", KIDS = "enfant_";

    private static final Object LOCK = new Object();

    /** Résultat d'une visite au serveur. Tout est vide s'il n'y a rien en cours. */
    public static final class Result {
        /** Nom de l'image arrivée dans la galerie. */
        public String file;
        /** Raison d'un échec définitif, ou 0. */
        public int error;
        /** Vrai s'il faut revenir plus tard. */
        public boolean again;
        /** État du dessin en cours, ou null si le serveur n'a pas répondu. */
        public DrawingClient.State state;
    }

    private final Context context;
    private final String slot;
    /** Adresse, code et demandes en cours. Exclu des sauvegardes (voir res/xml). */
    private final SharedPreferences prefs;

    public Pending(Context c, String slot) {
        context = c.getApplicationContext();
        this.slot = slot;
        prefs = context.getSharedPreferences("service", Context.MODE_PRIVATE);
    }

    public static Gallery gallery(Context c, String slot) {
        return new Gallery(c, slot.equals(KIDS) ? Gallery.KIDS : Gallery.NORMAL);
    }

    public DrawingClient client() { return new DrawingClient(prefs.getString("address", ""), prefs.getString("code", "")); }

    /** Numéro du dessin en cours, ou null. Serveur déconnecté : la demande attend, sans compter. */
    public String id() { return Server.isOff(prefs) ? null : prefs.getString(slot + "pending", null); }

    public void start(DrawingClient.State s, String description, int style) {
        prefs.edit().putString(slot + "pending", s.id).putString(slot + "description", description)
                .putInt(slot + "style", style).putInt(slot + "remaining", s.remainingSeconds).commit();
    }

    public void forget() { prefs.edit().remove(slot + "pending").commit(); }

    /** Dernière estimation du serveur. */
    public int remainingSeconds() { return prefs.getInt(slot + "remaining", 60); }

    /** Remet de côté une image prise par un écran qui s'est fermé avant de s'en servir. */
    public void keepUnseen(String file) {
        synchronized (LOCK) {
            if (!prefs.contains(slot + "unseen")) prefs.edit().putString(slot + "unseen", file).commit();
        }
    }

    /** Rend une seule fois l'image arrivée que l'écran n'a pas encore montrée, ou null. */
    public String takeUnseen() {
        synchronized (LOCK) {
            String file = prefs.getString(slot + "unseen", null);
            if (file != null) prefs.edit().remove(slot + "unseen").commit();
            return file;
        }
    }

    /** Rend une seule fois vrai si un dessin a échoué pendant l'absence de l'écran. */
    public boolean takeFailure() {
        boolean failed = prefs.getBoolean(slot + "failed", false);
        if (failed) prefs.edit().remove(slot + "failed").commit();
        return failed;
    }

    void rememberFailure() { prefs.edit().putBoolean(slot + "failed", true).commit(); }

    /** Demande des nouvelles au serveur et range l'image si elle est prête. Hors du fil principal. */
    public Result fetch() {
        synchronized (LOCK) {
            Result r = new Result();
            String id = id();
            if (id == null) return r;
            DrawingClient client = client();
            try {
                r.state = client.state(id);
                if (r.state.name.equals("done")) {
                    byte[] png = client.image(id);
                    if (!id.equals(id())) return r; // annulée pendant la réception
                    r.file = gallery(context, slot).add(png, prefs.getString(slot + "description", ""), prefs.getInt(slot + "style", 0));
                    if (r.file == null) {
                        r.error = R.string.ia_err_save;
                        forget();
                        return r;
                    }
                    prefs.edit().remove(slot + "pending").putString(slot + "unseen", r.file).commit();
                    try {
                        client.delete(id);
                    } catch (DrawingException ignored) {
                        // le serveur l'effacera lui-même au bout d'un jour
                    }
                } else if (r.state.name.equals("failed") || r.state.name.equals("cancelled")) {
                    r.error = R.string.ia_err_failed;
                } else {
                    prefs.edit().putInt(slot + "remaining", r.state.remainingSeconds).commit();
                    r.again = true;
                }
            } catch (DrawingException e) {
                if (e.temporary) r.again = true; // le réseau reviendra, l'image attend sur le serveur
                else r.error = e.messageRes;
            }
            if (r.error != 0) forget();
            return r;
        }
    }
}
