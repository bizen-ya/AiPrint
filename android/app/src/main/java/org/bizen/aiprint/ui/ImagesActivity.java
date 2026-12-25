package org.bizen.aiprint.ui;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.bizen.aiprint.R;
import org.bizen.aiprint.doc.BlockRenderer;
import org.bizen.aiprint.ia.FetchService;
import org.bizen.aiprint.ia.Pending;
import org.bizen.aiprint.kids.Gallery;
import org.bizen.aiprint.printer.MonoImage;

/** « Mes images » : tous les dessins créés par le serveur, à revoir, imprimer ou supprimer. */
public final class ImagesActivity extends LocalizedActivity implements PrintFlow.Host {
    /** Nom de l'image à ouvrir, ou à ajouter au ticket. */
    public static final String IMAGE = "image";
    /** Présent avec IMAGE quand l'image vient du mode enfant. */
    static final String FROM_KIDS = "enfant";

    private static final class Item implements Comparable<Item> {
        final Gallery from;
        final String name;

        Item(Gallery from, String name) {
            this.from = from;
            this.name = name;
        }

        @Override public int compareTo(Item o) { return o.name.compareTo(name); }
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService loader = Executors.newSingleThreadExecutor();
    private final LruCache<String, Bitmap> thumbnails = new LruCache<>(80);
    private final List<Item> items = new ArrayList<>();
    private Ui ui;
    private Prefs prefs;
    private Gallery normal, kids;
    private PrintFlow printing;
    private Item shown;
    private MonoImage page;

    private TextView title, message, messageAction;
    private LinearLayout messageBar;
    private FrameLayout body;
    private GridView grid;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        ui = new Ui(this);
        prefs = new Prefs(this);
        normal = new Gallery(this, Gallery.NORMAL);
        kids = new Gallery(this, Gallery.KIDS);
        printing = new PrintFlow(this, prefs, this);
        setContentView(build());
        load();
        String wanted = state == null ? getIntent().getStringExtra(IMAGE) : state.getString(IMAGE);
        for (Item i : items) if (i.name.equals(wanted)) shown = i;
        show();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (shown != null) out.putString(IMAGE, shown.name);
    }

    @Override protected void onResume() {
        super.onResume();
        FetchService.clearNotification(this, Pending.NORMAL);
        int before = items.size();
        load();
        if (shown == null && items.size() != before) show(); // une image est arrivée entre-temps
    }

    @Override protected void onDestroy() {
        printing.cancel();
        loader.shutdown();
        super.onDestroy();
    }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        show();
    }

    private void load() {
        items.clear();
        for (Gallery g : new Gallery[]{normal, kids}) for (String n : g.files()) items.add(new Item(g, n));
        Collections.sort(items);
    }

    // ---- Construction de l'écran

    private View build() {
        LinearLayout root = ui.column();
        LinearLayout bar = ui.row();
        bar.setBackgroundColor(ui.color(R.color.panel));
        bar.setPadding(ui.dp(4), ui.dp(4), ui.dp(8), ui.dp(4));
        View back = ui.icon(R.drawable.ic_back, R.string.kids_back, R.color.on_panel);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { goBack(); }
        });
        bar.addView(back);
        title = ui.label("", 20, R.color.on_panel);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setPadding(ui.dp(8), ui.dp(4), ui.dp(8), ui.dp(4));
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        bar.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        root.addView(bar);
        body = new FrameLayout(this);
        root.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        messageBar = ui.row();
        messageBar.setBackgroundColor(ui.color(R.color.on_panel));
        messageBar.setPadding(ui.dp(16), 0, ui.dp(8), 0);
        messageBar.setMinimumHeight(ui.dp(52));
        message = ui.label("", 15, R.color.panel);
        message.setPadding(0, ui.dp(10), ui.dp(8), ui.dp(10));
        messageBar.addView(message, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        messageAction = ui.button(R.string.cancel, true);
        messageAction.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { printing.cancel(); }
        });
        messageBar.addView(messageAction);
        messageBar.setVisibility(View.GONE);
        root.addView(messageBar);
        return root;
    }

    private void show() {
        page = null;
        // La liste garde sa position pendant qu'on regarde une image.
        android.os.Parcelable place = grid == null ? null : grid.onSaveInstanceState();
        body.removeAllViews();
        if (shown != null) {
            String text = shown.from == normal ? shown.from.description(shown.name) : "";
            title.setText(text.isEmpty() ? getString(R.string.menu_images) : text);
            title.setTextSize(text.isEmpty() ? 20 : 16);
            body.addView(single(shown));
            return;
        }
        title.setText(R.string.menu_images);
        title.setTextSize(20);
        if (items.isEmpty()) {
            TextView t = ui.label(getString(R.string.images_empty), 16, R.color.on_panel_soft);
            t.setGravity(Gravity.CENTER);
            t.setPadding(ui.dp(32), 0, ui.dp(32), 0);
            body.addView(t);
            return;
        }
        body.addView(list());
        if (place != null) grid.onRestoreInstanceState(place);
    }

    private View list() {
        final int columns = Math.max(3, getResources().getConfiguration().screenWidthDp / 150);
        final int side = (getResources().getDisplayMetrics().widthPixels - ui.dp(24 + 10 * (columns - 1))) / columns;
        grid = new GridView(this);
        grid.setNumColumns(columns);
        grid.setHorizontalSpacing(ui.dp(10));
        grid.setVerticalSpacing(ui.dp(10));
        grid.setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(12));
        grid.setClipToPadding(false);
        grid.setSelector(android.R.color.transparent);
        grid.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return items.size(); }
            @Override public Object getItem(int i) { return items.get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View old, ViewGroup parent) {
                ImageView v = (ImageView) old;
                if (v == null) {
                    v = new ImageView(ImagesActivity.this);
                    v.setLayoutParams(new AbsListView.LayoutParams(side, side));
                    v.setBackground(ui.round(R.color.paper, 12));
                    v.setPadding(ui.dp(6), ui.dp(6), ui.dp(6), ui.dp(6));
                }
                Item item = items.get(i);
                v.setTag(item.name);
                v.setContentDescription(getString(R.string.menu_images) + " " + (i + 1) + " " + (item.from == normal ? normal.description(item.name) : ""));
                Bitmap b = thumbnails.get(item.name);
                v.setImageBitmap(b);
                if (b == null) thumbnail(item, v);
                return v;
            }
        });
        grid.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> p, View v, int i, long id) {
                shown = items.get(i);
                show();
            }
        });
        return grid;
    }

    private void thumbnail(final Item item, final ImageView v) {
        loader.execute(new Runnable() {
            @Override public void run() {
                if (!item.name.equals(v.getTag())) return; // déjà sortie de l'écran
                final Bitmap b = item.from.thumbnail(item.name);
                if (b == null) return;
                thumbnails.put(item.name, b);
                main.post(new Runnable() {
                    @Override public void run() { if (item.name.equals(v.getTag())) v.setImageBitmap(b); }
                });
            }
        });
    }

    private View single(final Item item) {
        LinearLayout l = ui.column();
        ScrollView scroll = new ScrollView(this);
        LinearLayout desk = ui.column();
        desk.setGravity(Gravity.CENTER_HORIZONTAL);
        desk.setPadding(ui.dp(20), ui.dp(18), ui.dp(20), ui.dp(18));
        final ImageView paper = new ImageView(this);
        paper.setBackgroundColor(ui.color(R.color.paper));
        paper.setElevation(ui.dp(3));
        paper.setAdjustViewBounds(true);
        paper.setPadding(ui.dp(12), ui.dp(16), ui.dp(12), ui.dp(16));
        desk.addView(paper, new LinearLayout.LayoutParams(Math.min(ui.dp(420),
                getResources().getDisplayMetrics().widthPixels - ui.dp(40)), ViewGroup.LayoutParams.WRAP_CONTENT));
        scroll.addView(desk);
        l.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        LinearLayout bottom = ui.column();
        bottom.setBackgroundColor(ui.color(R.color.panel));
        bottom.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(12));
        LinearLayout row = ui.row();
        TextView add = ui.button(R.string.images_add, false);
        add.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (printing.isBusy()) return;
                prefs.setKidsMode(false);
                startActivity(new Intent(ImagesActivity.this, MainActivity.class).putExtra(IMAGE, item.name)
                        .putExtra(FROM_KIDS, item.from == kids).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP));
                finish();
            }
        });
        row.addView(add, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        View delete = ui.icon(R.drawable.ic_delete, R.string.delete, R.color.danger);
        delete.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { if (!printing.isBusy()) confirmDelete(item); }
        });
        row.addView(delete);
        bottom.addView(row);
        TextView print = ui.button(R.string.print, true);
        print.setMinHeight(ui.dp(52));
        print.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { print(item); }
        });
        bottom.addView(print, ui.full(8));
        l.addView(bottom);

        final int width = prefs.printerModel().widthDots;
        loader.execute(new Runnable() {
            @Override public void run() {
                final MonoImage ink = item.from.print(item.name, width);
                final Bitmap b = ink == null ? null : BlockRenderer.preview(ink, ui.color(R.color.ink));
                main.post(new Runnable() {
                    @Override public void run() {
                        if (shown != item) return;
                        page = ink;
                        paper.setImageBitmap(b);
                    }
                });
            }
        });
        return l;
    }

    private void confirmDelete(final Item item) {
        new AlertDialog.Builder(this).setMessage(R.string.images_delete_ask).setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) {
                        item.from.delete(item.name);
                        shown = null;
                        load();
                        show();
                    }
                }).show();
    }

    private void print(final Item item) {
        if (page == null) return;
        printing.print(new PrintFlow.Source() {
            @Override public MonoImage image() {
                int width = prefs.printerModel().widthDots; // l'imprimante vient peut-être de changer
                return page != null && page.width == width ? page : item.from.print(item.name, width);
            }
        }, 1);
    }

    private void goBack() {
        if (printing.isBusy()) return;
        if (shown == null) {
            finish();
            return;
        }
        shown = null;
        show();
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() { goBack(); }

    // ---- Impression

    private final Runnable hide = new Runnable() {
        @Override public void run() { messageBar.setVisibility(View.GONE); }
    };

    @Override public void onBusy(boolean on) {
        body.setAlpha(on ? 0.5f : 1f);
        if (!on) hide.run();
    }

    @Override public void onStep(int messageRes, int percent) {
        main.removeCallbacks(hide);
        message.setText(getString(messageRes) + (percent > 0 ? " " + percent + " %" : ""));
        messageAction.setVisibility(View.VISIBLE);
        messageBar.setVisibility(View.VISIBLE);
    }

    @Override public void onMessage(int messageRes) {
        main.removeCallbacks(hide);
        message.setText(messageRes);
        messageAction.setVisibility(View.GONE);
        messageBar.setVisibility(View.VISIBLE);
        main.postDelayed(hide, 7000);
    }

    @Override public void onPrinterChanged() {}

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        printing.onResult(request, result);
    }

    @Override public void onRequestPermissionsResult(int request, String[] names, int[] results) {
        super.onRequestPermissionsResult(request, names, results);
        printing.onPermissions(request, results);
    }
}
