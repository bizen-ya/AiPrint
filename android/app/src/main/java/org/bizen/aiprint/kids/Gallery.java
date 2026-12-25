package org.bizen.aiprint.kids;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.bizen.aiprint.doc.BlockRenderer;
import org.bizen.aiprint.printer.Dither;
import org.bizen.aiprint.printer.MonoImage;

/** Les derniers dessins créés par le serveur dans un mode, gardés sur l'appareil. */
public final class Gallery {
    private static final int KEEP = 200;

    public static final String NORMAL = "vignettes", KIDS = "enfant";

    private final File dir;

    public Gallery(Context c, String mode) {
        dir = new File(c.getFilesDir(), mode);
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
    public synchronized String add(byte[] png, String description, int style) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(png, 0, png.length, o);
        if (o.outWidth <= 0 || o.outWidth > 4096 || o.outHeight > 4096) return null;
        String name = null;
        for (long t = System.currentTimeMillis(); name == null || new File(dir, name).exists(); t++)
            name = String.format(java.util.Locale.ROOT, "%015d.png", t);
        File part = new File(dir, name + ".part");
        try (FileOutputStream out = new FileOutputStream(part)) {
            out.write(png);
        } catch (IOException e) {
            part.delete();
            return null;
        }
        try (FileOutputStream out = new FileOutputStream(note(name))) {
            out.write((style + "\n" + description).getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            // l'image passe avant sa description
        }
        if (!part.renameTo(new File(dir, name))) return null;
        List<String> names = files();
        for (int i = KEEP; i < names.size(); i++) delete(names.get(i));
        return name;
    }

    public void delete(String name) {
        new File(dir, name).delete();
        note(name).delete();
    }

    private File note(String name) { return new File(dir, name.replace(".png", ".txt")); }

    private String[] details(String name) {
        try {
            String[] s = new String(Files.readAllBytes(note(name).toPath()), StandardCharsets.UTF_8).split("\n", 2);
            if (s.length == 2) return s;
        } catch (IOException e) {
            // dessin d'une ancienne version, sans description
        }
        return new String[]{"0", ""};
    }

    /** Ce qui avait été demandé, ou une chaîne vide. */
    public String description(String name) { return details(name)[1]; }

    public int style(String name) {
        try {
            return Integer.parseInt(details(name)[0]);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Le fichier d'origine. Refuse tout nom qui ne vient pas de {@link #files}. */
    public byte[] read(String name) throws IOException {
        if (!name.matches("\\d{15}\\.png")) throw new IOException("nom refusé");
        return Files.readAllBytes(new File(dir, name).toPath());
    }

    public Bitmap thumbnail(String name) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = 2;
        o.inPreferredConfig = Bitmap.Config.RGB_565;
        return BitmapFactory.decodeFile(new File(dir, name).getPath(), o);
    }

    /** Vrai pour une fresque : un dessin en largeur, à imprimer le long du papier. */
    public static boolean isWide(int width, int height) { return height > 0 && width > 2 * height; }

    public boolean isWide(String name) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(new File(dir, name).getPath(), o);
        return isWide(o.outWidth, o.outHeight);
    }

    /** Une fresque telle qu'on la regarde, sa hauteur prenant toute la largeur du papier. */
    public MonoImage flat(String name, int paper) {
        Bitmap b = BitmapFactory.decodeFile(new File(dir, name).getPath());
        return b == null ? null : ink(b, Math.max(1, Math.round(b.getWidth() * (paper / (float) b.getHeight()))));
    }

    /** Le dessin en points noirs et blancs, ou null s'il n'existe plus. */
    public MonoImage print(String name, int width) {
        if (isWide(name)) return Fresco.turned(flat(name, width));
        Bitmap b = BitmapFactory.decodeFile(new File(dir, name).getPath());
        return b == null ? null : ink(b, width);
    }

    private static MonoImage ink(Bitmap b, int width) {
        int height = Math.max(1, Math.round(b.getHeight() * (width / (float) b.getWidth())));
        int[] gray = BlockRenderer.toGray(Bitmap.createScaledBitmap(b, width, height, true));
        return Dither.looksLikeLineArt(gray) ? Dither.threshold(gray, width, height, 150) : Dither.photo(gray, width, height);
    }
}
