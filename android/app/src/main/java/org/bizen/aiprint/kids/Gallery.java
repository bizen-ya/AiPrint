package org.bizen.aiprint.kids;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.bizen.aiprint.doc.BlockRenderer;
import org.bizen.aiprint.printer.Dither;
import org.bizen.aiprint.printer.MonoImage;

/** Les derniers dessins inventés par l'enfant, gardés sur l'appareil. */
public final class Gallery {
    private static final int KEEP = 40;

    private final File dir;

    public Gallery(Context c) {
        dir = new File(c.getFilesDir(), "enfant");
        dir.mkdirs();
    }

    /** Du plus récent au plus ancien. */
    public List<String> files() {
        List<String> names = new ArrayList<>();
        String[] all = dir.list();
        if (all != null) for (String n : all) if (n.endsWith(".png")) names.add(n);
        Collections.sort(names, Collections.reverseOrder());
        return names;
    }

    public int count() { return files().size(); }

    /** Garde le dessin et rend son nom, ou null si l'image est illisible. */
    public String add(byte[] png) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(png, 0, png.length, o);
        if (o.outWidth <= 0 || o.outWidth > 4096 || o.outHeight > 4096) return null;
        String name = String.format(java.util.Locale.ROOT, "%015d.png", System.currentTimeMillis());
        File part = new File(dir, name + ".part");
        try (FileOutputStream out = new FileOutputStream(part)) {
            out.write(png);
        } catch (IOException e) {
            part.delete();
            return null;
        }
        if (!part.renameTo(new File(dir, name))) return null;
        List<String> names = files();
        for (int i = KEEP; i < names.size(); i++) new File(dir, names.get(i)).delete();
        return name;
    }

    public Bitmap thumbnail(String name) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = 2;
        return BitmapFactory.decodeFile(new File(dir, name).getPath(), o);
    }

    /** Le dessin en points noirs et blancs, ou null s'il n'existe plus. */
    public MonoImage print(String name, int width) {
        Bitmap b = BitmapFactory.decodeFile(new File(dir, name).getPath());
        if (b == null) return null;
        int height = Math.max(1, Math.round(b.getHeight() * (width / (float) b.getWidth())));
        int[] gray = BlockRenderer.toGray(Bitmap.createScaledBitmap(b, width, height, true));
        return Dither.looksLikeLineArt(gray) ? Dither.threshold(gray, width, height, 150) : Dither.photo(gray, width, height);
    }
}
