package org.bizen.aiprint.doc;

import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;

/** Le ticket en cours : une suite d'éléments, de haut en bas. */
public final class Ticket {
    public final List<Block> blocks = new ArrayList<>();

    public String toJson() {
        JSONArray a = new JSONArray();
        try {
            for (Block b : blocks) a.put(b.toJson());
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        return a.toString();
    }

    /** Un contenu illisible donne un ticket vide plutôt qu'un plantage au démarrage. */
    public static Ticket fromJson(String json) {
        Ticket t = new Ticket();
        try {
            JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length(); i++) t.blocks.add(Block.fromJson(a.getJSONObject(i)));
        } catch (JSONException | IllegalArgumentException e) {
            t.blocks.clear();
        }
        return t;
    }
}
