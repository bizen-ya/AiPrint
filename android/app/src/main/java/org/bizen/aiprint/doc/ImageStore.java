package org.bizen.aiprint.doc;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.Rect;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.util.Size;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.bizen.aiprint.printer.Dither;

/** Copies des images importées, à une taille suffisante pour l'impression. */
public final class ImageStore {
    private static final int MAX_WIDTH = 1200;
    private static final int MAX_HEIGHT = 4800;
    private static final int MAX_PDF_PAGES = 10;

    private final Context context;
    private final File dir;

    public ImageStore(Context context) {
        this.context = context.getApplicationContext();
        dir = new File(context.getFilesDir(), "images");
        dir.mkdirs();
    }

    /** Importe une image (un élément) ou un PDF (un élément par page, dix au plus). */
    public List<Block> importUri(Uri uri) throws IOException {
        // Refuse les chemins directs qu'une autre application pourrait nous glisser.
        if (!ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) throw new IOException("adresse refusée");
        List<Block> out = new ArrayList<>();
        try {
            if ("application/pdf".equals(context.getContentResolver().getType(uri))) importPdf(uri, out);
            else out.add(store(decode(uri)));
        } catch (RuntimeException e) { // fournisseur ou fichier défectueux
            throw new IOException(e);
        }
        return out;
    }

    /** Vignette reçue du serveur, sans ses marges blanches. */
    public Block importDrawing(byte[] png) throws IOException {
        Bitmap b = BitmapFactory.decodeByteArray(png, 0, png.length);
        if (b == null) throw new IOException("image illisible");
        if (org.bizen.aiprint.kids.Gallery.isWide(b.getWidth(), b.getHeight())) { // une fresque suit la longueur du papier
            android.graphics.Matrix turn = new android.graphics.Matrix();
            turn.setRotate(90);
            b = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), turn, true);
        }
        Block block = store(trim(b));
        block.lineArt = true;
        return block;
    }

    private Bitmap decode(Uri uri) throws IOException {
        // ImageDecoder applique l'orientation de la photo et convertit les couleurs.
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.getContentResolver(), uri),
                new ImageDecoder.OnHeaderDecodedListener() {
                    @Override public void onHeaderDecoded(ImageDecoder d, ImageDecoder.ImageInfo info,
                                                          ImageDecoder.Source source) {
                        d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                        Size s = info.getSize();
                        float k = Math.min(1f, Math.min(MAX_WIDTH / (float) s.getWidth(),
                                MAX_HEIGHT / (float) s.getHeight()));
                        d.setTargetSize(Math.max(1, Math.round(s.getWidth() * k)),
                                Math.max(1, Math.round(s.getHeight() * k)));
                    }
                });
    }

    private void importPdf(Uri uri, List<Block> out) throws IOException {
        ParcelFileDescriptor fd = context.getContentResolver().openFileDescriptor(uri, "r");
        if (fd == null) throw new IOException("PDF illisible");
        try (PdfRenderer pdf = new PdfRenderer(fd)) {
            for (int i = 0; i < Math.min(MAX_PDF_PAGES, pdf.getPageCount()); i++) {
                Bitmap b;
                try (PdfRenderer.Page page = pdf.openPage(i)) {
                    int h = Math.max(1, Math.min(MAX_HEIGHT, MAX_WIDTH * page.getHeight() / page.getWidth()));
                    b = Bitmap.createBitmap(MAX_WIDTH, h, Bitmap.Config.ARGB_8888);
                    b.eraseColor(Color.WHITE);
                    page.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT);
                }
                Block block = store(trim(b));
                block.contrast = 40;
                block.brightness = 0;
                out.add(block);
            }
        }
    }

    private Block store(Bitmap source) throws IOException {
        Bitmap flat = Bitmap.createBitmap(source.getWidth(), source.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(flat);
        c.drawColor(Color.WHITE); // la transparence devient du papier
        c.drawBitmap(source, 0, 0, null);
        Block block = new Block(Block.Type.IMAGE);
        block.lineArt = Dither.looksLikeLineArt(BlockRenderer.toGray(flat));
        block.file = UUID.randomUUID() + ".png";
        try (FileOutputStream o = new FileOutputStream(new File(dir, block.file))) {
            if (!flat.compress(Bitmap.CompressFormat.PNG, 100, o)) throw new IOException("écriture impossible");
        }
        return block;
    }

    /** Retire les marges blanches : sur 5 cm de papier, elles rendraient le texte illisible. */
    static Bitmap trim(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight();
        int[] gray = BlockRenderer.toGray(b);
        Rect r = new Rect(w, h, 0, 0);
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++)
                if (gray[y * w + x] < 235) r.union(x, y);
        if (r.left >= r.right || r.top >= r.bottom) return b;
        int m = 8;
        int left = Math.max(0, r.left - m), top = Math.max(0, r.top - m);
        return Bitmap.createBitmap(b, left, top, Math.min(w, r.right + m) - left, Math.min(h, r.bottom + m) - top);
    }

    public Bitmap load(String name) {
        return BitmapFactory.decodeFile(new File(dir, name).getPath());
    }

    /** Supprime les images qui ne servent plus. */
    public void keepOnly(Ticket ticket) {
        Set<String> used = new HashSet<>();
        for (Block b : ticket.blocks) used.add(b.file);
        File[] files = dir.listFiles();
        if (files != null) for (File f : files) if (!used.contains(f.getName())) f.delete();
    }
}
