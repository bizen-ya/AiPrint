package org.bizen.aiprint.doc;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.oned.Code128Writer;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.bizen.aiprint.R;
import org.bizen.aiprint.printer.Dither;
import org.bizen.aiprint.printer.MonoImage;

/** Transforme les éléments en points noirs et blancs, exactement tels qu'ils seront imprimés. */
public final class BlockRenderer {
    /** Les tailles des éléments sont exprimées pour cette largeur. */
    private static final float REFERENCE_WIDTH = 576f;
    /** Garde-fou : environ 1,3 m de papier à 300 dpi. */
    private static final int MAX_HEIGHT = 16000;

    /** L'élément ne peut pas être imprimé ; messageRes dit pourquoi. */
    public static final class RenderException extends Exception {
        public final int messageRes;

        RenderException(int messageRes) {
            super("render error");
            this.messageRes = messageRes;
        }
    }

    private final Context context;
    private final ImageStore images;

    public BlockRenderer(Context context, ImageStore images) {
        this.context = context;
        this.images = images;
    }

    public MonoImage render(Block b, int width) throws RenderException {
        float k = width / REFERENCE_WIDTH;
        switch (b.type) {
            case TEXT: return text(b, width, k);
            case LIST: return list(b, width, k);
            case IMAGE: return image(b, width);
            case CODE: return code(b, width, k);
            default: return line(b, width, k);
        }
    }

    /** Assemble les éléments avec un petit espace entre eux. */
    public static MonoImage join(List<MonoImage> parts, int width) {
        int gap = gap(width);
        int h = 0;
        for (MonoImage p : parts) h += p.height + gap;
        MonoImage out = new MonoImage(width, Math.max(0, h - gap));
        int y = 0;
        for (MonoImage p : parts) {
            out.paste(p, y);
            y += p.height + gap;
        }
        return out;
    }

    public static int gap(int width) { return Math.round(14 * width / REFERENCE_WIDTH); }

    private static TextPaint paint(Block b, float k) {
        Typeface face = Typeface.SANS_SERIF;
        if (b.font == Block.SERIF) face = Typeface.SERIF;
        else if (b.font == Block.MONO) face = Typeface.MONOSPACE;
        else if (b.font == Block.HAND) face = Typeface.create("cursive", Typeface.NORMAL);
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        p.setTypeface(Typeface.create(face, b.bold ? Typeface.BOLD : Typeface.NORMAL));
        p.setTextSize(Math.max(10, b.size * k));
        p.setColor(b.inverted ? Color.WHITE : Color.BLACK);
        return p;
    }

    private static StaticLayout layout(String s, TextPaint p, int width, int align) {
        Layout.Alignment a = align == Block.CENTER ? Layout.Alignment.ALIGN_CENTER
                : align == Block.RIGHT ? Layout.Alignment.ALIGN_OPPOSITE : Layout.Alignment.ALIGN_NORMAL;
        return StaticLayout.Builder.obtain(s, 0, s.length(), p, Math.max(1, width)).setAlignment(a)
                .setIncludePad(false).setLineSpacing(0, 1.05f).build();
    }

    private MonoImage text(Block b, int width, float k) throws RenderException {
        if (b.text.trim().isEmpty()) throw new RenderException(R.string.render_empty_text);
        int margin = Math.round((b.inverted ? 18 : 6) * k);
        StaticLayout l = layout(b.text, paint(b, k), width - 2 * margin, b.align);
        int pad = Math.round((b.inverted ? 14 : 4) * k);
        Bitmap bmp = blank(width, l.getHeight() + 2 * pad, b.inverted ? Color.BLACK : Color.WHITE);
        Canvas c = new Canvas(bmp);
        c.translate(margin, pad);
        l.draw(c);
        return inkFromText(bmp);
    }

    private MonoImage list(Block b, int width, float k) throws RenderException {
        if (b.text.trim().isEmpty()) throw new RenderException(R.string.render_empty_list);
        TextPaint p = paint(b, k);
        float box = p.getTextSize() * 0.72f;
        int margin = Math.round(6 * k);
        int indent = Math.round(margin + box + p.getTextSize() * 0.45f);
        int space = Math.round(p.getTextSize() * 0.3f);
        String[] items = b.text.split("\n");
        StaticLayout[] layouts = new StaticLayout[items.length];
        boolean[] checked = new boolean[items.length];
        int h = margin;
        for (int i = 0; i < items.length; i++) {
            String s = items[i].trim();
            checked[i] = s.startsWith(SharedText.CHECKED);
            if (checked[i]) s = s.substring(SharedText.CHECKED.length()).trim();
            if (s.isEmpty() || checked[i] && b.style == Block.HIDE_CHECKED) continue;
            layouts[i] = layout(s, p, width - indent - margin, Block.LEFT);
            h += layouts[i].getHeight() + space;
        }
        if (h == margin) throw new RenderException(b.text.contains(SharedText.CHECKED) ? R.string.render_all_checked : R.string.render_empty_list);
        Bitmap bmp = blank(width, h, Color.WHITE);
        Canvas c = new Canvas(bmp);
        Paint frame = new Paint(Paint.ANTI_ALIAS_FLAG);
        frame.setStyle(Paint.Style.STROKE);
        frame.setStrokeWidth(Math.max(2, 3.5f * k));
        int y = margin;
        for (int i = 0; i < layouts.length; i++) {
            StaticLayout l = layouts[i];
            if (l == null) continue;
            float mid = y + l.getLineBottom(0) / 2f;
            RectF r = new RectF(margin, mid - box / 2, margin + box, mid + box / 2);
            c.drawRoundRect(r, 5 * k, 5 * k, frame);
            if (checked[i]) {
                c.drawLine(r.left + box * 0.2f, mid, r.left + box * 0.42f, mid + box * 0.25f, frame);
                c.drawLine(r.left + box * 0.42f, mid + box * 0.25f, r.left + box * 0.82f, mid - box * 0.27f, frame);
            }
            c.save();
            c.translate(indent, y);
            l.draw(c);
            c.restore();
            y += l.getHeight() + space;
        }
        return inkFromText(bmp);
    }

    private MonoImage image(Block b, int width) throws RenderException {
        Bitmap src = images.load(b.file);
        if (src == null) throw new RenderException(R.string.render_no_image);
        boolean quarter = b.rotation % 180 != 0;
        int w = Math.max(8, width * b.widthPercent / 100);
        int sw = quarter ? src.getHeight() : src.getWidth();
        int sh = quarter ? src.getWidth() : src.getHeight();
        int h = Math.max(1, Math.round(sh * (w / (float) sw)));
        if (h > MAX_HEIGHT) throw new RenderException(R.string.render_too_long);
        Bitmap bmp = blank(w, h, Color.WHITE);
        Matrix m = new Matrix();
        m.postTranslate(-src.getWidth() / 2f, -src.getHeight() / 2f);
        m.postRotate(b.rotation);
        m.postTranslate(sw / 2f, sh / 2f);
        m.postScale(w / (float) sw, h / (float) sh);
        // Réduction progressive : un seul passage bilinéaire abîmerait les traits fins.
        while (sw > 2 * w) {
            src = Bitmap.createScaledBitmap(src, Math.max(1, src.getWidth() / 2), Math.max(1, src.getHeight() / 2), true);
            m.preScale(2, 2);
            sw /= 2;
        }
        new Canvas(bmp).drawBitmap(src, m, new Paint(Paint.FILTER_BITMAP_FLAG));
        int[] gray = toGray(bmp);
        Dither.adjust(gray, b.brightness, b.contrast);
        MonoImage ink = b.lineArt ? Dither.threshold(gray, w, h, 150) : Dither.photo(gray, w, h);
        return center(ink, width);
    }

    private MonoImage code(Block b, int width, float k) throws RenderException {
        if (b.text.trim().isEmpty()) throw new RenderException(R.string.render_empty_code);
        String content = b.text.trim();
        BitMatrix m;
        try {
            if (b.style == Block.QR) {
                Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
                hints.put(EncodeHintType.MARGIN, 0);
                hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
                hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
                m = new QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 0, 0, hints);
            } else {
                Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
                hints.put(EncodeHintType.MARGIN, 0);
                m = new Code128Writer().encode(content, BarcodeFormat.CODE_128, 0, 1, hints);
            }
        } catch (WriterException | IllegalArgumentException e) {
            throw new RenderException(b.style == Block.QR ? R.string.render_qr_too_long : R.string.render_bad_barcode);
        }
        boolean qr = b.style == Block.QR;
        int quiet = qr ? 8 : 20; // zone blanche exigée autour du code
        int fits = width / (m.getWidth() + quiet);
        int scale = Math.min(fits, Math.max(3, width * b.widthPercent / 100 / m.getWidth()));
        if (scale < 2) throw new RenderException(qr ? R.string.render_qr_too_long : R.string.render_bad_barcode);
        int w = m.getWidth() * scale;
        int pad = qr ? 4 * scale : Math.round(10 * k);
        int codeHeight = qr ? m.getHeight() * scale : Math.round(130 * k);
        Bitmap caption = null;
        if (!qr) {
            Block label = new Block(Block.Type.TEXT);
            label.size = 30;
            label.font = Block.MONO;
            StaticLayout l = layout(content, paint(label, k), width, Block.CENTER);
            caption = blank(width, l.getHeight(), Color.WHITE);
            l.draw(new Canvas(caption));
        }
        int captionHeight = caption == null ? 0 : caption.getHeight() + Math.round(8 * k);
        MonoImage out = new MonoImage(width, codeHeight + 2 * pad + captionHeight);
        int left = (width - w) / 2;
        for (int y = 0; y < m.getHeight(); y++) {
            int top = pad + (qr ? y * scale : 0);
            int bottom = qr ? top + scale : top + codeHeight;
            for (int x = 0; x < m.getWidth(); x++)
                if (m.get(x, y)) out.fillRect(left + x * scale, top, left + (x + 1) * scale, bottom);
        }
        if (caption != null) out.paste(inkFromText(caption), out.height - caption.getHeight());
        return out;
    }

    private MonoImage line(Block b, int width, float k) {
        int thick = Math.max(2, Math.round(4 * k));
        int h = b.style == Block.BLANK ? Math.round(60 * k) : Math.round(24 * k);
        MonoImage out = new MonoImage(width, h);
        int top = (h - thick) / 2;
        if (b.style == Block.SOLID) out.fillRect(0, top, width, top + thick);
        if (b.style == Block.DASHED || b.style == Block.DOTTED) {
            int on = b.style == Block.DASHED ? Math.round(24 * k) : thick;
            int step = b.style == Block.DASHED ? Math.round(38 * k) : thick * 3;
            for (int x = 0; x < width; x += step) out.fillRect(x, top, x + on, top + thick);
        }
        return out;
    }

    private static Bitmap blank(int w, int h, int color) throws RenderException {
        if (h > MAX_HEIGHT) throw new RenderException(R.string.render_too_long);
        Bitmap b = Bitmap.createBitmap(w, Math.max(1, h), Bitmap.Config.ARGB_8888);
        b.eraseColor(color);
        return b;
    }

    private static MonoImage center(MonoImage src, int width) {
        if (src.width == width) return src;
        MonoImage out = new MonoImage(width, src.height);
        int left = (width - src.width) / 2;
        for (int y = 0; y < src.height; y++)
            for (int x = 0; x < src.width; x++) if (src.get(x, y)) out.set(left + x, y);
        return out;
    }

    /** Texte net au seuil ; seuls les émojis, en couleur, reçoivent une trame. */
    public static MonoImage inkFromText(Bitmap bmp) {
        int w = bmp.getWidth(), h = bmp.getHeight();
        int[] px = new int[w * h];
        bmp.getPixels(px, 0, w, 0, 0, w, h);
        int[] bayer = {0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5};
        MonoImage out = new MonoImage(w, h);
        for (int i = 0; i < px.length; i++) {
            int r = Color.red(px[i]), g = Color.green(px[i]), b = Color.blue(px[i]);
            boolean color = Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) > 24;
            int x = i % w, y = i / w;
            int level = color ? bayer[(y / 2 % 4) * 4 + x / 2 % 4] * 14 + 20 : 140;
            if (luminance(px[i]) < level) out.set(x, y);
        }
        return out;
    }

    public static int[] toGray(Bitmap b) {
        int[] px = new int[b.getWidth() * b.getHeight()];
        b.getPixels(px, 0, b.getWidth(), 0, 0, b.getWidth(), b.getHeight());
        for (int i = 0; i < px.length; i++) px[i] = luminance(px[i]);
        return px;
    }

    private static int luminance(int c) {
        return (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000;
    }

    /** Aperçu : encre sur fond transparent. */
    public static Bitmap preview(MonoImage m, int ink) {
        int[] px = new int[m.width * m.height];
        for (int y = 0; y < m.height; y++)
            for (int x = 0; x < m.width; x++) if (m.get(x, y)) px[y * m.width + x] = ink;
        return Bitmap.createBitmap(px, m.width, Math.max(1, m.height), Bitmap.Config.ARGB_8888);
    }

    public String message(RenderException e) { return context.getString(e.messageRes); }
}
