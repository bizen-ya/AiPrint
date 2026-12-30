package org.bizen.aiprint.printer;

/** Conversion de niveaux de gris (0 = noir, 255 = blanc) en points noirs ou blancs. */
public final class Dither {
    private Dither() {}

    /** Trame de Floyd-Steinberg en serpentin, pour les photos. */
    public static MonoImage photo(int[] gray, int width, int height) {
        MonoImage out = new MonoImage(width, height);
        float[] cur = new float[width + 2];
        float[] next = new float[width + 2];
        for (int y = 0; y < height; y++) {
            boolean ltr = (y & 1) == 0;
            int dir = ltr ? 1 : -1;
            for (int i = 0; i < width; i++) {
                int x = ltr ? i : width - 1 - i;
                float v = gray[y * width + x] + cur[x + 1];
                boolean black = v < 128f;
                if (black) out.set(x, y);
                float err = v - (black ? 0f : 255f);
                cur[x + 1 + dir] += err * 7f / 16f;
                next[x + 1 - dir] += err * 3f / 16f;
                next[x + 1] += err * 5f / 16f;
                next[x + 1 + dir] += err / 16f;
            }
            float[] t = cur;
            cur = next;
            next = t;
            java.util.Arrays.fill(next, 0f);
        }
        return out;
    }

    /** Seuil net, pour les dessins, logos et documents. */
    public static MonoImage threshold(int[] gray, int width, int height, int level) {
        MonoImage out = new MonoImage(width, height);
        for (int y = 0; y < height; y++)
            for (int x = 0; x < width; x++)
                if (gray[y * width + x] < level) out.set(x, y);
        return out;
    }

    /** brightness et contrast vont de -100 à 100. Modifie le tableau. */
    public static void adjust(int[] gray, int brightness, int contrast) {
        int[] lut = new int[256];
        float c = contrast >= 0 ? 1f + contrast / 50f : 1f + contrast / 125f;
        for (int i = 0; i < 256; i++) {
            float v = (i - 128) * c + 128 + brightness * 1.27f;
            lut[i] = Math.max(0, Math.min(255, Math.round(v)));
        }
        for (int i = 0; i < gray.length; i++) gray[i] = lut[gray[i]];
    }

    /** Étale les gris d'une photo du noir au blanc, puis l'éclaircit : le papier thermique assombrit les demi-teintes. */
    public static void levels(int[] gray) {
        int[] count = new int[256];
        for (int v : gray) count[v]++;
        int ignored = gray.length / 100, low = 0, high = 255;
        for (int n = count[0]; low < 255 && n <= ignored; n += count[++low]) { }
        for (int n = count[255]; high > 0 && n <= ignored; n += count[--high]) { }
        // Une photo presque unie garde son aspect, au lieu de faire ressortir son grain.
        float range = Math.max(110, high - low), start = Math.max(0, Math.min(255 - range, (low + high - range) / 2f));
        int[] lut = new int[256];
        for (int i = 0; i < 256; i++) {
            float v = Math.max(0, Math.min(1, (i - start) / range));
            lut[i] = Math.round(255 * (float) Math.pow(v, 0.8));
        }
        for (int i = 0; i < gray.length; i++) gray[i] = lut[gray[i]];
    }

    /** Vrai si presque tout est noir ou blanc : dessin, capture de texte, document scanné. */
    public static boolean looksLikeLineArt(int[] gray) {
        int extreme = 0;
        for (int v : gray) if (v < 48 || v > 215) extreme++;
        return gray.length > 0 && extreme >= gray.length * 0.88;
    }
}
