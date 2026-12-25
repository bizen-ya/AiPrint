package org.bizen.aiprint.doc;

import org.json.JSONException;
import org.json.JSONObject;

/** Un élément du ticket. Les champs inutiles à un type gardent leur valeur par défaut. */
public final class Block {
    public enum Type { TEXT, LIST, IMAGE, CODE, LINE }

    public static final int LEFT = 0, CENTER = 1, RIGHT = 2;
    public static final int SANS = 0, SERIF = 1, MONO = 2, HAND = 3;
    public static final int QR = 0, BARCODE = 1;
    /** Style d'une liste. */
    public static final int HIDE_CHECKED = 1;
    public static final int SOLID = 0, DASHED = 1, DOTTED = 2, BLANK = 3;

    public final Type type;
    /** Texte, lignes de la liste, contenu du code, ou description d'une vignette. */
    public String text = "";
    /** Taille du texte, en points d'une imprimante de 576 points. */
    public int size = 40;
    public boolean bold;
    public boolean inverted;
    public int align = LEFT;
    public int font = SANS;
    /** Nom du fichier image dans le dossier de l'application. */
    public String file = "";
    public boolean lineArt;
    public int brightness = 10;
    public int contrast = 10;
    public int rotation;
    /** Largeur en % du papier, pour les images et les codes. */
    public int widthPercent = 100;
    /** Variante : genre de code, style de trait ou de vignette, liste sans ses lignes cochées. */
    public int style;

    public Block(Type type) {
        this.type = type;
        if (type == Type.CODE) widthPercent = 60;
    }

    public JSONObject toJson() throws JSONException {
        return new JSONObject().put("type", type.name()).put("text", text).put("size", size)
                .put("bold", bold).put("inverted", inverted).put("align", align).put("font", font)
                .put("file", file).put("lineArt", lineArt).put("brightness", brightness)
                .put("contrast", contrast).put("rotation", rotation)
                .put("widthPercent", widthPercent).put("style", style);
    }

    public static Block fromJson(JSONObject o) throws JSONException {
        Block b = new Block(Type.valueOf(o.getString("type")));
        b.text = o.optString("text", b.text);
        b.size = o.optInt("size", b.size);
        b.bold = o.optBoolean("bold");
        b.inverted = o.optBoolean("inverted");
        b.align = o.optInt("align");
        b.font = o.optInt("font");
        b.file = o.optString("file");
        b.lineArt = o.optBoolean("lineArt");
        b.brightness = o.optInt("brightness", b.brightness);
        b.contrast = o.optInt("contrast", b.contrast);
        b.rotation = o.optInt("rotation");
        b.widthPercent = o.optInt("widthPercent", b.widthPercent);
        b.style = o.optInt("style");
        return b;
    }

    public Block copy() { return copy(type); }

    /** Les mêmes réglages, sous un autre type. */
    Block copy(Type as) {
        try {
            return fromJson(toJson().put("type", as.name()));
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }
}
