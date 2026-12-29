package org.bizen.aiprint.ia;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Ce que fait le serveur en ce moment, tous appareils confondus. Il ne dit jamais ce qui est dessiné. */
public final class Activity {
    public static final class Drawing {
        /** vignette, photo ou fresque ; et pour un dessin terminé : done, failed ou cancelled. */
        public final String kind, device, state;
        /** Secondes : avant la fin, de calcul, depuis la fin. */
        public final int remaining, seconds, ago;
        public final float progress;

        Drawing(JSONObject o) {
            kind = o.optString("kind");
            device = o.optString("device");
            state = o.optString("state");
            remaining = o.optInt("remaining");
            seconds = o.optInt("seconds");
            ago = o.optInt("ago");
            progress = (float) o.optDouble("progress", 0);
        }
    }

    public static final class Device {
        public final String name;
        public final int ago;

        Device(JSONObject o) {
            name = o.optString("name");
            ago = o.optInt("ago");
        }
    }

    /** Dessin en cours, ou null. */
    public final Drawing running;
    public final List<Drawing> waiting, finished;
    public final List<Device> devices;
    /** Ce qui retient le premier dessin : gpu, memory, ou vide. */
    public final String reason;

    Activity(JSONObject o) throws JSONException {
        JSONObject now = o.optJSONObject("running");
        running = now == null ? null : new Drawing(now);
        reason = o.isNull("reason") ? "" : o.optString("reason");
        waiting = drawings(o.getJSONArray("waiting"));
        finished = drawings(o.getJSONArray("finished"));
        List<Device> all = new ArrayList<>();
        JSONArray a = o.getJSONArray("devices");
        for (int i = 0; i < a.length(); i++) all.add(new Device(a.getJSONObject(i)));
        devices = Collections.unmodifiableList(all);
    }

    private static List<Drawing> drawings(JSONArray a) throws JSONException {
        List<Drawing> all = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) all.add(new Drawing(a.getJSONObject(i)));
        return Collections.unmodifiableList(all);
    }
}
