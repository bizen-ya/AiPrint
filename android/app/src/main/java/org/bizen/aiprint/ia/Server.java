package org.bizen.aiprint.ia;

import android.content.Context;
import android.content.SharedPreferences;
import org.bizen.aiprint.R;
import org.bizen.aiprint.ia.DrawingClient.DrawingException;

/** Le serveur de dessins choisi par l'utilisateur, et ce qu'on sait de son état. */
public final class Server {
    public static final int OK = 0, NONE = 1, UNREACHABLE = 2, REFUSED = 3;

    private final Context context;
    /** Exclu des sauvegardes (voir res/xml). */
    private final SharedPreferences prefs;

    public Server(Context c) {
        context = c.getApplicationContext();
        prefs = context.getSharedPreferences("service", Context.MODE_PRIVATE);
    }

    public String address() { return prefs.getString("address", ""); }

    /** Dernier état connu, sans attendre le réseau. */
    public int state() { return prefs.getString("code", null) == null ? NONE : prefs.getInt("state", OK); }

    public boolean isReady() { return state() == OK; }

    /** Interroge le serveur, hors du fil principal, et rend son état. */
    public int check() {
        String code = prefs.getString("code", null), address = address();
        if (code == null) return NONE;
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

    public void connect(String address, String code) {
        prefs.edit().putString("address", address).putString("code", code).putInt("state", OK).commit();
    }

    /** Oublie le code et les dessins en cours. L'adresse reste, pour se reconnecter plus vite ; les images reçues aussi. */
    public void disconnect() {
        SharedPreferences.Editor e = prefs.edit().remove("code").remove("state");
        for (String slot : new String[]{Pending.NORMAL, Pending.KIDS}) {
            e.remove(slot + "pending");
            FetchService.cancel(context, slot);
        }
        e.commit();
    }
}
