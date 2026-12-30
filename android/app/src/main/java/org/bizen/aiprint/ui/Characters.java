package org.bizen.aiprint.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ImageDecoder;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import org.bizen.aiprint.R;
import org.bizen.aiprint.kids.KidsArt;

/** Photo changée en personnage dessiné : choix du style, prise de vue, préparation de l'image. */
final class Characters {
    static final int REQ_CAMERA = 11, REQ_GALLERY = 12;
    /** Noms attendus par le service, dans l'ordre des icônes et des libellés. */
    static final String[] STYLES = {"manga", "animal", "bd", "superheros", "pirate", "astronaute", "robot", "magicien"};
    private static final String[] ICONS = {"🌸", "🐱", "💬", "🦸", "☠", "🚀", "🤖", "🧙"};
    private static final int[] NAMES = {R.string.hero_manga, R.string.hero_animal, R.string.hero_comic,
            R.string.hero_super, R.string.hero_pirate, R.string.hero_space, R.string.hero_robot, R.string.hero_wizard};
    private static final int SIDE = 768;

    private final Activity activity;
    private final Vignettes vignettes;
    private final Ui ui;
    /** Garde le style choisi : Android peut fermer l'écran pendant la prise de vue. */
    private final SharedPreferences prefs;
    private final PhotoSource<byte[]> photos;

    Characters(Activity activity, final Vignettes vignettes) {
        this.activity = activity;
        this.vignettes = vignettes;
        ui = new Ui(activity);
        prefs = activity.getSharedPreferences("service", Context.MODE_PRIVATE);
        photos = new PhotoSource<byte[]>(activity, REQ_CAMERA, REQ_GALLERY) {
            @Override byte[] prepare(ImageDecoder.Source source) throws IOException { return Characters.prepare(source); }
            @Override void ready(byte[] jpeg) {
                if (jpeg == null) vignettes.fail(R.string.import_failed);
                else vignettes.create(jpeg, STYLES[prefs.getInt("hero", 0)]);
            }
            @Override void unavailable() { vignettes.fail(R.string.hero_no_camera); }
        };
    }

    void choose() {
        LinearLayout l = ui.column();
        l.setPadding(ui.dp(20), ui.dp(14), ui.dp(20), 0);
        final LinearLayout[] tiles = new LinearLayout[STYLES.length];
        LinearLayout row = null;
        for (int i = 0; i < STYLES.length; i++) {
            final int index = i;
            if (i % 4 == 0) {
                row = new LinearLayout(activity);
                l.addView(row, ui.full(i == 0 ? 0 : 8));
            }
            LinearLayout t = ui.column();
            t.setGravity(Gravity.CENTER);
            t.setPadding(ui.dp(2), ui.dp(10), ui.dp(2), ui.dp(8));
            t.setAccessibilityDelegate(new Ui.ButtonRole());
            t.addView(new ImageView(activity), new LinearLayout.LayoutParams(ui.dp(40), ui.dp(40)));
            TextView name = ui.label(activity.getString(NAMES[i]), 13, R.color.on_panel);
            name.setGravity(Gravity.CENTER);
            name.setMaxLines(1);
            name.setAutoSizeTextTypeUniformWithConfiguration(7, 13, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            LinearLayout.LayoutParams np = ui.full(6);
            np.height = ui.dp(22);
            t.addView(name, np);
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { select(tiles, index); }
            });
            tiles[i] = t;
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            if (i % 4 > 0) p.leftMargin = ui.dp(8);
            row.addView(t, p);
        }
        select(tiles, prefs.getInt("hero", 0));
        l.addView(ui.label(activity.getString(R.string.hero_private), 13, R.color.on_panel_soft), ui.full(14));
        ScrollView s = new ScrollView(activity);
        s.addView(l);
        new AlertDialog.Builder(activity).setTitle(R.string.hero_title).setView(s)
                .setPositiveButton(R.string.hero_camera, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) { photos.camera(); }
                })
                .setNeutralButton(R.string.hero_gallery, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) { photos.gallery(); }
                })
                .setNegativeButton(R.string.cancel, null).show();
    }

    private void select(LinearLayout[] tiles, int chosen) {
        prefs.edit().putInt("hero", chosen).apply();
        for (int i = 0; i < tiles.length; i++) {
            boolean on = i == chosen;
            tiles[i].setSelected(on);
            tiles[i].setBackground(ui.option(on, R.color.field, 18));
            ((ImageView) tiles[i].getChildAt(0)).setImageDrawable(
                    new IconDrawable(KidsArt.iconFont(activity), ICONS[i], ui.color(Ui.mark(i))));
            ((TextView) tiles[i].getChildAt(1)).setTextColor(ui.color(on ? R.color.accent : R.color.on_panel));
        }
    }

    /** À appeler depuis onActivityResult de l'écran. */
    void onResult(int request, int result, Intent data) { photos.onResult(request, result, data); }

    /** Carré de 768 px, plutôt pris vers le haut d'une photo verticale : le visage y est. Sans date ni lieu. */
    static byte[] prepare(ImageDecoder.Source source) throws IOException {
        Bitmap b = PhotoSource.decode(source, SIDE);
        int side = Math.min(b.getWidth(), b.getHeight());
        int left = (b.getWidth() - side) / 2, top = Math.round((b.getHeight() - side) * 0.3f);
        Bitmap square = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888);
        square.eraseColor(0xFFFFFFFF);
        new Canvas(square).drawBitmap(b, new Rect(left, top, left + side, top + side), new Rect(0, 0, SIDE, SIDE),
                new Paint(Paint.FILTER_BITMAP_FLAG));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        square.compress(Bitmap.CompressFormat.JPEG, 88, out);
        return out.toByteArray();
    }
}
