package org.bizen.aiprint.ia;

import android.content.Context;
import android.content.SharedPreferences;
import org.bizen.aiprint.R;
import org.bizen.aiprint.ia.DrawingClient.DrawingException;

/** Le serveur de dessins choisi par l'utilisateur, et ce qu'on sait de son état. */
public final class Server {
    public static final int OK = 0, NONE = 1, UNREACHABLE = 2, REFUSED = 3, OFF = 4;

    private static final String[] SLOTS = {Pending.NORMAL, Pending.KIDS};

    private final Context context;
    /** Exclu des sauvegardes (voir res/xml). */
    private final SharedPreferences prefs;

    public Server(Context c) {
        context = c.getApplicationContext();
        prefs = context.getSharedPreferences("service", Context.MODE_PRIVATE);
    }

    public String address() { return prefs.getString("address", ""); }

    /** Dernier état connu, sans attendre le réseau. */
    public int state() {
        return prefs.getString("code", null) == null ? NONE : isOff(prefs) ? OFF : prefs.getInt("state", OK);
    }

    /** Vrai si l'utilisateur a déconnecté le serveur : on ne lui parle plus, mais on garde ses réglages. */
    static boolean isOff(SharedPreferences prefs) { return prefs.getBoolean("off", false); }

    public boolean isReady() { return state() == OK; }

    /** Interroge le serveur, hors du fil principal, et rend son état. */
    public int check() {
        String code = prefs.getString("code", null), address = address();
        if (code == null || isOff(prefs)) return state();
        int state = OK;
        try {
            new DrawingClient(address, code).check();
        } catch (DrawingException e) {
            state = e.messageRes == R.string.ia_err_code ? REFUSED : UNREACHABLE;
        }
        // Déconnecté ou changé entre-temps : cette réponse ne compte plus.
        if (code.equals(prefs.getString("code", null)) && address.equals(address())) prefs.edit().putInt("state", state).commit();
        return state();
    }

    /** Activité du serveur, hors du fil principal ; null si elle est inconnue. */
    public Activity activity() {
        String code = prefs.getString("code", null);
        if (code == null || isOff(prefs)) return null;
        try {
            return new DrawingClient(address(), code).activity();
        } catch (DrawingException e) {
            return null;
        }
    }

    public void connect(String address, String code) {
        SharedPreferences.Editor e = prefs.edit();
        if (!address.equals(address())) for (String slot : SLOTS) e.remove(slot + "pending"); // dessins d'un autre serveur
        e.putString("address", address).putString("code", code).putInt("state", OK).remove("off").commit();
        reconnect();
    }

    /** Reprend avec l'adresse et le code gardés. Un dessin commencé avant la déconnexion sera récupéré. */
    public void reconnect() {
        prefs.edit().remove("off").commit();
        for (String slot : SLOTS) FetchService.schedule(context, slot);
    }

    /** Ne parle plus au serveur. L'adresse, le code et les dessins en cours sont gardés. */
    public void disconnect() {
        prefs.edit().putBoolean("off", true).commit();
        for (String slot : SLOTS) FetchService.cancel(context, slot);
    }
}
