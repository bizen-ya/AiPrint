package org.bizen.aiprint.ia;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.bizen.aiprint.R;
import org.json.JSONException;
import org.json.JSONObject;

/** Dialogue avec le service AiPrint du serveur, qui crée les vignettes. À appeler hors du fil principal. */
public final class DrawingClient {
    public static final String[] STYLES = {"trait", "autocollant", "gravure", "pictogramme",
            "coloriage", "mignon", "fresque"};
    /** Styles du mode enfant. */
    public static final int KIDS_COLORING = 4, KIDS_CUTE = 5, KIDS_FRESCO = 6;
    private static final int MAX_BYTES = 20 * 1024 * 1024;

    public static final class DrawingException extends Exception {
        public final int messageRes;
        /** Vrai si un nouvel essai plus tard peut réussir : réseau coupé, serveur occupé. */
        public final boolean temporary;

        DrawingException(int messageRes, boolean temporary) {
            super("drawing error");
            this.messageRes = messageRes;
            this.temporary = temporary;
        }
    }

    public static final class State {
        public final String id;
        /** waiting, running, done, failed ou cancelled. */
        public final String name;
        public final int remainingSeconds;

        State(JSONObject o) throws JSONException {
            id = o.getString("id");
            name = o.getString("state");
            remainingSeconds = o.optInt("remaining");
        }
    }

    private final String base;
    private final String code;

    public DrawingClient(String base, String code) {
        this.base = base;
        this.code = code;
    }

    /** Adresse complète et en HTTPS, ou null si elle est inutilisable. */
    public static String cleanAddress(String typed) {
        String s = typed.trim();
        if (s.toLowerCase(Locale.ROOT).startsWith("http://")) return null; // le code passerait en clair
        if (!s.toLowerCase(Locale.ROOT).startsWith("https://")) s = "https://" + s;
        while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        try {
            return new URL(s).getHost().contains(".") ? s : null;
        } catch (IOException e) {
            return null;
        }
    }

    public void check() throws DrawingException { call("GET", "/api/access"); }

    /** Activité du serveur, ou null s'il est trop ancien pour la donner. */
    public Activity activity() throws DrawingException {
        try {
            return new Activity(new JSONObject(new String(call("GET", "/api/activity"), StandardCharsets.UTF_8)));
        } catch (JSONException e) {
            return null;
        } catch (DrawingException e) {
            if (e.messageRes == R.string.ia_err_answer) return null;
            throw e;
        }
    }

    /** Modèle de l'appareil, que le serveur montre dans son activité. */
    public static String deviceName() {
        String s = String.valueOf(android.os.Build.MODEL).replaceAll("[^ -~]", "").trim();
        return s.length() > 40 ? s.substring(0, 40) : s;
    }

    public State create(String description, String style) throws DrawingException { return create(description, style, 0); }

    /** age : 3, 6 ou 9, le début de la tranche d'âge, ou 0 pour ne rien préciser. */
    public State create(String description, String style, int age) throws DrawingException {
        try {
            JSONObject wish = new JSONObject().put("description", description).put("style", style);
            if (age > 0) wish.put("age", age);
            return state(call("POST", "/api/images", wish.toString().getBytes(StandardCharsets.UTF_8), "application/json"));
        } catch (JSONException e) {
            throw new DrawingException(R.string.ia_err_answer, false);
        }
    }

    /** Change une photo JPEG en personnage. Le serveur l'efface dès que le dessin est terminé. */
    public State createCharacter(byte[] jpeg, String style) throws DrawingException {
        return state(call("POST", "/api/characters?style=" + style, jpeg, "image/jpeg"));
    }

    public State state(String id) throws DrawingException { return state(call("GET", "/api/images/" + id)); }

    public byte[] image(String id) throws DrawingException {
        return call("GET", "/api/images/" + id + "/image");
    }

    public void delete(String id) throws DrawingException { call("DELETE", "/api/images/" + id); }

    private static State state(byte[] json) throws DrawingException {
        try {
            return new State(new JSONObject(new String(json, StandardCharsets.UTF_8)));
        } catch (JSONException e) {
            throw new DrawingException(R.string.ia_err_answer, false);
        }
    }

    private byte[] call(String method, String path) throws DrawingException { return call(method, path, null, null); }

    private byte[] call(String method, String path, byte[] body, String type) throws DrawingException {
        HttpURLConnection c = null;
        int status;
        try {
            c = (HttpURLConnection) new URL(base + path).openConnection();
            c.setRequestMethod(method);
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            c.setInstanceFollowRedirects(false); // ne jamais porter le code à une autre adresse
            c.setRequestProperty("Authorization", "Bearer " + code);
            c.setRequestProperty("X-AiPrint-Device", deviceName());
            c.setRequestProperty("User-Agent", "AiPrint"); // celui d'Android donne le modèle, que le journal du serveur web garderait
            if (body != null) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", type);
                c.getOutputStream().write(body);
            }
            status = c.getResponseCode();
            if (status >= 200 && status < 300) return read(c.getInputStream());
        } catch (IOException e) {
            throw new DrawingException(R.string.ia_err_network, true);
        } catch (IllegalArgumentException e) { // caractère interdit dans le code
            throw new DrawingException(R.string.ia_err_code, false);
        } finally {
            if (c != null) c.disconnect();
        }
        if (status == 401) throw new DrawingException(R.string.ia_err_code, false);
        if (status == 404 && path.startsWith("/api/images/")) throw new DrawingException(R.string.ia_err_lost, false);
        if (status == 429) throw new DrawingException(R.string.ia_err_busy, false);
        if (status >= 500) throw new DrawingException(R.string.ia_err_down, true);
        throw new DrawingException(R.string.ia_err_answer, false);
    }

    private static byte[] read(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n;
        while ((n = in.read(buffer)) >= 0) {
            out.write(buffer, 0, n);
            if (out.size() > MAX_BYTES) throw new IOException("réponse trop longue");
        }
        return out.toByteArray();
    }
}
