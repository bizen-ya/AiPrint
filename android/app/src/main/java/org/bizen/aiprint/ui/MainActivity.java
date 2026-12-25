package org.bizen.aiprint.ui;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.ClipData;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.IOException;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.bizen.aiprint.R;
import org.bizen.aiprint.ble.PrintController;
import org.bizen.aiprint.ble.PrintException;
import org.bizen.aiprint.ble.PrintJob;
import org.bizen.aiprint.doc.Block;
import org.bizen.aiprint.doc.BlockRenderer;
import org.bizen.aiprint.doc.ImageStore;
import org.bizen.aiprint.doc.Ticket;
import org.bizen.aiprint.printer.MonoImage;
import org.bizen.aiprint.printer.PrinterModel;
import org.bizen.aiprint.printer.PrinterStatus;

/** L'écran unique : le ticket tel qu'il sortira, les éléments à ajouter, et l'impression. */
public final class MainActivity extends Activity implements BlockSheet.Host, Vignettes.Host {
    private static final int REQ_PERMISSION = 1, REQ_BLUETOOTH = 2, REQ_PICK = 3;
    private static final int MAX_ROWS = 40000;
    private static final int MAX_COPIES = 20;

    /** Aperçu d'un élément : son image en points, ou la raison pour laquelle il ne s'imprime pas. */
    private static final class Rendered {
        MonoImage ink;
        String error;
        FrameLayout view;
        /** Numéro du dernier rendu demandé, pour ignorer les résultats dépassés. */
        int version;
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService renderThread = Executors.newSingleThreadExecutor();
    private final Map<Block, Rendered> rendered = new IdentityHashMap<>();
    private Ui ui;
    private Prefs prefs;
    private ImageStore images;
    private BlockRenderer renderer;
    private Ticket ticket;
    private PrinterStatus printerStatus;
    private BluetoothAdapter adapter;
    private PrintController printing;
    private int copies = 1;
    /** À reprendre une fois l'autorisation donnée ou le Bluetooth allumé. */
    private Runnable afterBluetooth;

    private ScrollView scroll;
    private LinearLayout paper;
    private TextView empty, length, copiesLabel, chip, notice, noticeAction, stepLabel;
    private LinearLayout noticeBar, idleBar, busyBar;
    private ProgressBar progress;
    private BlockSheet sheet;
    private Vignettes vignettes;
    private View newTicket;
    private LinearLayout drawingBar;
    private TextView drawingLabel;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Diagnostic.watchCrashes(this);
        ui = new Ui(this);
        prefs = new Prefs(this);
        images = new ImageStore(this);
        renderer = new BlockRenderer(this, images);
        BluetoothManager bm = (BluetoothManager) getSystemService(Context.BLUETOOTH_SERVICE);
        adapter = bm == null ? null : bm.getAdapter();
        printing = new PrintController(this, adapter);
        vignettes = new Vignettes(this, this);
        ticket = Ticket.fromJson(prefs.ticket());
        images.keepOnly(ticket);
        setContentView(build());
        rebuildPaper();
        refreshChip();
        if (state == null) receive(getIntent());
        if (Diagnostic.hasNewCrash(this)) Diagnostic.show(this);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        receive(intent);
    }

    @Override protected void onResume() {
        super.onResume();
        vignettes.resume();
    }

    @Override protected void onPause() {
        super.onPause();
        vignettes.pause();
        prefs.setTicket(ticket.toJson());
    }

    @Override protected void onDestroy() {
        if (sheet != null) sheet.dismiss();
        printing.cancel();
        vignettes.close();
        renderThread.shutdown();
        super.onDestroy();
    }

    // ---- Construction de l'écran

    private View build() {
        LinearLayout root = ui.column();
        root.addView(topBar());
        root.addView(ticketBar());

        scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        LinearLayout desk = ui.column();
        desk.setGravity(Gravity.CENTER_HORIZONTAL);
        desk.setPadding(ui.dp(24), ui.dp(20), ui.dp(24), ui.dp(20));
        paper = ui.column();
        paper.setBackgroundColor(ui.color(R.color.paper));
        paper.setElevation(ui.dp(3));
        paper.setMinimumHeight(ui.dp(120));
        paper.setPadding(ui.dp(10), ui.dp(16), ui.dp(10), ui.dp(16));
        desk.addView(paper, new LinearLayout.LayoutParams(Math.min(ui.dp(360),
                getResources().getDisplayMetrics().widthPixels - ui.dp(48)), ViewGroup.LayoutParams.WRAP_CONTENT));
        empty = ui.label("", 15, R.color.on_panel_soft);
        empty.setGravity(Gravity.CENTER);
        empty.setText(R.string.empty_hint);
        desk.addView(empty, ui.full(4));
        scroll.addView(desk);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        root.addView(drawingBar());

        noticeBar = ui.row();
        noticeBar.setPadding(ui.dp(16), 0, ui.dp(4), 0);
        noticeBar.setBackgroundColor(ui.color(R.color.on_panel));
        notice = ui.label("", 14, R.color.panel);
        notice.setPadding(0, ui.dp(12), 0, ui.dp(12));
        noticeBar.addView(notice, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        noticeAction = ui.label(getString(R.string.undo), 14, R.color.panel);
        noticeAction.setTypeface(Typeface.DEFAULT_BOLD);
        noticeAction.setGravity(Gravity.CENTER);
        noticeAction.setMinHeight(ui.dp(48));
        noticeAction.setPadding(ui.dp(14), 0, ui.dp(14), 0);
        noticeBar.addView(noticeAction);
        noticeBar.setVisibility(View.GONE);
        root.addView(noticeBar);

        LinearLayout bottom = ui.column();
        bottom.setBackgroundColor(ui.color(R.color.panel));
        bottom.setPadding(ui.dp(12), ui.dp(6), ui.dp(12), ui.dp(12));
        bottom.addView(addBar());
        bottom.addView(idleBar(), ui.full(6));
        bottom.addView(busyBar(), ui.full(6));
        root.addView(bottom);
        return root;
    }

    private View topBar() {
        LinearLayout bar = ui.row();
        bar.setBackgroundColor(ui.color(R.color.panel));
        bar.setPadding(ui.dp(16), ui.dp(4), ui.dp(4), ui.dp(4));
        TextView title = ui.label(getString(R.string.app_name), 20, R.color.on_panel);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        bar.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        chip = ui.label("", 14, R.color.on_panel);
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setMinHeight(ui.dp(40));
        chip.setPadding(ui.dp(12), 0, ui.dp(14), 0);
        chip.setBackground(ui.touchable(R.color.field, 20));
        chip.setCompoundDrawablePadding(ui.dp(6));
        android.graphics.drawable.Drawable icon = getDrawable(R.drawable.ic_printer).mutate();
        icon.setTint(ui.color(R.color.accent));
        icon.setBounds(0, 0, ui.dp(20), ui.dp(20));
        chip.setCompoundDrawablesRelative(icon, null, null, null);
        chip.setAccessibilityDelegate(new Ui.ButtonRole());
        chip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (printing.isBusy()) return;
                if (prefs.printerAddress() == null) choosePrinter(null);
                else showPrinter();
            }
        });
        bar.addView(chip);

        final View menu = ui.icon(R.drawable.ic_menu, R.string.menu, R.color.on_panel);
        menu.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showMenu(menu); }
        });
        bar.addView(menu);
        return bar;
    }

    private View ticketBar() {
        LinearLayout bar = ui.row();
        bar.setBackgroundColor(ui.color(R.color.panel));
        bar.setPadding(ui.dp(16), 0, ui.dp(16), ui.dp(10));
        TextView b = ui.label(getString(R.string.menu_new), 15, R.color.accent);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setMinHeight(ui.dp(44));
        b.setPadding(ui.dp(12), 0, ui.dp(16), 0);
        b.setCompoundDrawablePadding(ui.dp(6));
        android.graphics.drawable.Drawable plus = getDrawable(R.drawable.ic_plus).mutate();
        plus.setTint(ui.color(R.color.accent));
        plus.setBounds(0, 0, ui.dp(20), ui.dp(20));
        b.setCompoundDrawablesRelative(plus, null, null, null);
        b.setBackground(ui.touchable(R.color.field, 12));
        b.setAccessibilityDelegate(new Ui.ButtonRole());
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { newTicket(); }
        });
        newTicket = b;
        bar.addView(b);
        length = ui.label("", 14, R.color.on_panel_soft);
        length.setGravity(Gravity.END);
        bar.addView(length, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        return bar;
    }

    private void newTicket() {
        if (ticket.blocks.isEmpty() || printing.isBusy()) return;
        String before = ticket.toJson();
        ticket = new Ticket();
        rebuildPaper();
        prefs.setTicket(ticket.toJson());
        notice(R.string.cleared, before);
    }

    private View drawingBar() {
        drawingBar = ui.row();
        drawingBar.setBackgroundColor(ui.color(R.color.panel));
        drawingBar.setPadding(ui.dp(16), 0, ui.dp(4), 0);
        ProgressBar wheel = new ProgressBar(this);
        drawingBar.addView(wheel, new LinearLayout.LayoutParams(ui.dp(22), ui.dp(22)));
        drawingLabel = ui.label("", 14, R.color.on_panel);
        drawingLabel.setPadding(ui.dp(12), ui.dp(8), 0, ui.dp(8));
        drawingBar.addView(drawingLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView cancel = ui.button(R.string.cancel, false);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { vignettes.cancel(); }
        });
        drawingBar.addView(cancel);
        drawingBar.setVisibility(View.GONE);
        return drawingBar;
    }

    // ---- Vignettes

    @Override public void onVignetteProgress(String text) {
        drawingBar.setVisibility(text == null ? View.GONE : View.VISIBLE);
        if (text != null) drawingLabel.setText(text);
    }

    @Override public void onVignetteReady(final byte[] png, final String description, final int style) {
        renderThread.execute(new Runnable() {
            @Override public void run() {
                Block block = null;
                try {
                    block = images.importDrawing(png);
                    block.text = description;
                    block.style = style;
                } catch (IOException | OutOfMemoryError e) {
                    // signalé ci-dessous
                }
                final Block ready = block;
                main.post(new Runnable() {
                    @Override public void run() {
                        if (isDestroyed()) return;
                        if (ready == null) {
                            notice(R.string.import_failed, null);
                            return;
                        }
                        insert(ready, ticket.blocks.size(), false);
                        prefs.setTicket(ticket.toJson());
                        notice(R.string.ia_ready, null);
                        if (sheet == null) reveal(ready);
                    }
                });
            }
        });
    }

    @Override public void onVignetteError(int messageRes) { notice(messageRes, null); }

    @Override public void onDrawAgain(Block b) { vignettes.ask(b.text, b.style); }

    private View addBar() {
        LinearLayout bar = ui.row();
        int[] icons = {R.drawable.ic_text, R.drawable.ic_list, R.drawable.ic_image, R.drawable.ic_sparkle,
                R.drawable.ic_code, R.drawable.ic_line};
        int[] labels = {R.string.add_text, R.string.add_list, R.string.add_image, R.string.add_ia,
                R.string.add_code, R.string.add_line};
        final Block.Type[] types = {Block.Type.TEXT, Block.Type.LIST, Block.Type.IMAGE, null,
                Block.Type.CODE, Block.Type.LINE}; // null : vignette
        for (int i = 0; i < types.length; i++) {
            final Block.Type type = types[i];
            LinearLayout b = ui.column();
            b.setGravity(Gravity.CENTER);
            b.setPadding(0, ui.dp(8), 0, ui.dp(8));
            b.setBackground(ui.touchable(R.color.panel, 12));
            b.setAccessibilityDelegate(new Ui.ButtonRole());
            ImageView icon = new ImageView(this);
            icon.setImageResource(icons[i]);
            icon.setImageTintList(android.content.res.ColorStateList.valueOf(ui.color(R.color.accent)));
            b.addView(icon, new LinearLayout.LayoutParams(ui.dp(26), ui.dp(26)));
            TextView t = ui.label(getString(labels[i]), 13, R.color.on_panel);
            t.setGravity(Gravity.CENTER);
            t.setMaxLines(1);
            t.setAutoSizeTextTypeUniformWithConfiguration(8, 13, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            LinearLayout.LayoutParams tp = ui.full(2);
            tp.height = ui.dp(24);
            b.addView(t, tp);
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (type == null) vignettes.ask("", 0);
                    else if (type == Block.Type.IMAGE) pickImage();
                    else insert(new Block(type), ticket.blocks.size(), true);
                }
            });
            bar.addView(b, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }
        return bar;
    }

    private View idleBar() {
        idleBar = ui.row();
        View less = ui.icon(R.drawable.ic_minus, R.string.fewer_copies, R.color.on_panel);
        View more = ui.icon(R.drawable.ic_plus, R.string.more_copies, R.color.on_panel);
        copiesLabel = ui.label("1", 17, R.color.on_panel);
        copiesLabel.setGravity(Gravity.CENTER);
        copiesLabel.setMinWidth(ui.dp(26));
        setCopies(1);
        less.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { setCopies(copies - 1); }
        });
        more.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { setCopies(copies + 1); }
        });
        idleBar.addView(less);
        idleBar.addView(copiesLabel);
        idleBar.addView(more);
        TextView print = ui.button(R.string.print, true);
        print.setMinHeight(ui.dp(52));
        print.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { print(false); }
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        p.leftMargin = ui.dp(10);
        idleBar.addView(print, p);
        return idleBar;
    }

    private void setCopies(int n) {
        copies = Math.max(1, Math.min(MAX_COPIES, n));
        copiesLabel.setText(String.valueOf(copies));
        copiesLabel.setContentDescription(getString(R.string.copies, copies));
    }

    private View busyBar() {
        busyBar = ui.row();
        LinearLayout l = ui.column();
        stepLabel = ui.label("", 15, R.color.on_panel);
        l.addView(stepLabel);
        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        l.addView(progress, ui.full(4));
        busyBar.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView cancel = ui.button(R.string.cancel, false);
        cancel.setMinHeight(ui.dp(52));
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                printing.cancel();
                stepLabel.setText(R.string.step_cancel);
            }
        });
        busyBar.addView(cancel);
        busyBar.setVisibility(View.GONE);
        return busyBar;
    }

    // ---- Le ticket

    private void rebuildPaper() {
        paper.removeAllViews();
        rendered.clear();
        for (Block b : ticket.blocks) {
            addView(b, paper.getChildCount());
            render(b);
        }
        refreshLength();
    }

    private void addView(final Block b, int index) {
        final Rendered r = new Rendered();
        r.view = new FrameLayout(this);
        r.view.setMinimumHeight(ui.dp(14));
        int margin = Math.round(BlockRenderer.gap(576) / 576f * paperWidth() / 2);
        r.view.setForeground(ui.touchable(android.R.color.transparent, 0));
        r.view.setAccessibilityDelegate(new Ui.ButtonRole());
        r.view.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { edit(b); }
        });
        LinearLayout.LayoutParams p = ui.full(0);
        p.topMargin = p.bottomMargin = margin;
        paper.addView(r.view, index, p);
        rendered.put(b, r);
    }

    private int paperWidth() {
        ViewGroup.LayoutParams p = paper.getLayoutParams();
        return p.width - paper.getPaddingLeft() - paper.getPaddingRight();
    }

    private void render(final Block b) {
        final Rendered r = rendered.get(b);
        if (r == null) return;
        final int version = ++r.version;
        final Block snapshot = b.copy();
        final int width = prefs.printerModel().widthDots;
        final int inkColor = ui.color(R.color.ink);
        renderThread.execute(new Runnable() {
            @Override public void run() {
                if (r.version != version) return; // un réglage plus récent attend déjà
                MonoImage ink = null;
                Bitmap preview = null;
                String error = null;
                try {
                    ink = renderer.render(snapshot, width);
                    preview = BlockRenderer.preview(ink, inkColor);
                } catch (BlockRenderer.RenderException e) {
                    error = renderer.message(e);
                }
                final MonoImage finalInk = ink;
                final Bitmap finalPreview = preview;
                final String finalError = error;
                main.post(new Runnable() {
                    @Override public void run() {
                        if (r.version == version) show(b, r, finalInk, finalPreview, finalError);
                    }
                });
            }
        });
    }

    private void show(Block b, Rendered r, MonoImage ink, Bitmap preview, String error) {
        r.ink = ink;
        r.error = error;
        r.view.removeAllViews();
        int[] names = {R.string.edit_text, R.string.edit_list, R.string.edit_image, R.string.edit_code, R.string.edit_line};
        if (error == null) {
            ImageView v = new ImageView(this);
            v.setImageBitmap(preview);
            v.setScaleType(ImageView.ScaleType.FIT_XY);
            r.view.addView(v, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    Math.max(1, Math.round(ink.height * (paperWidth() / (float) ink.width)))));
            r.view.setContentDescription(getString(names[b.type.ordinal()]) + " " + b.text);
        } else {
            TextView t = ui.label(error, 14, R.color.on_panel_soft);
            t.setTextColor(0xFF5A6874); // toujours sur papier clair
            t.setGravity(Gravity.CENTER);
            t.setPadding(ui.dp(8), ui.dp(14), ui.dp(8), ui.dp(14));
            r.view.addView(t);
            r.view.setContentDescription(error);
        }
        refreshLength();
    }

    private void refreshLength() {
        boolean none = ticket.blocks.isEmpty();
        empty.setVisibility(none ? View.VISIBLE : View.GONE);
        length.setVisibility(none ? View.INVISIBLE : View.VISIBLE);
        newTicket.setEnabled(!none);
        newTicket.setAlpha(none ? 0.4f : 1f);
        PrinterModel m = prefs.printerModel();
        int rows = 0;
        for (Block b : ticket.blocks) {
            Rendered r = rendered.get(b);
            if (r != null && r.ink != null) rows += r.ink.height + BlockRenderer.gap(m.widthDots);
        }
        length.setText(getString(R.string.paper_length,
                String.format(java.util.Locale.getDefault(), "%.1f", m.dotsToCm(rows))));
    }

    private void insert(Block b, int index, boolean edit) {
        ticket.blocks.add(index, b);
        addView(b, index);
        render(b);
        refreshLength();
        if (edit) edit(b);
    }

    private void edit(Block b) {
        if (sheet != null || printing.isBusy()) return;
        hideNotice();
        sheet = new BlockSheet(this, b, this);
        sheet.show();
    }

    @Override public void onBlockChanged(Block b) { render(b); }

    @Override public void onMove(Block b, int direction) {
        int from = ticket.blocks.indexOf(b), to = from + direction;
        if (from < 0 || to < 0 || to >= ticket.blocks.size()) return;
        ticket.blocks.remove(from);
        ticket.blocks.add(to, b);
        View v = paper.getChildAt(from);
        paper.removeViewAt(from);
        paper.addView(v, to);
        reveal(b);
    }

    @Override public void onDuplicate(Block b) { insert(b.copy(), ticket.blocks.indexOf(b) + 1, false); }

    @Override public void onDelete(Block b) {
        final String before = ticket.toJson();
        remove(b);
        notice(R.string.deleted, before);
    }

    private void remove(Block b) {
        int i = ticket.blocks.indexOf(b);
        if (i < 0) return;
        ticket.blocks.remove(i);
        paper.removeViewAt(i);
        rendered.remove(b);
        refreshLength();
    }

    @Override public void onSheetShown(int height) {
        scroll.setPadding(0, 0, 0, height);
        if (sheet != null) reveal(sheet.block());
    }

    @Override public void onSheetClosed(Block b) {
        sheet = null;
        scroll.setPadding(0, 0, 0, 0);
        // Un élément laissé vide n'a pas sa place sur le ticket.
        boolean needsText = b.type == Block.Type.TEXT || b.type == Block.Type.LIST || b.type == Block.Type.CODE;
        if (needsText && b.text.trim().isEmpty()) remove(b);
        prefs.setTicket(ticket.toJson());
    }

    private void reveal(final Block b) {
        scroll.post(new Runnable() {
            @Override public void run() {
                Rendered r = rendered.get(b);
                if (r != null) scroll.smoothScrollTo(0, Math.max(0, r.view.getTop() + paper.getTop() - ui.dp(16)));
            }
        });
    }

    /** Message en bas de l'écran ; {@code undo} est le ticket à rétablir, ou null. */
    private void notice(int text, final String undo) {
        notice.setText(text);
        noticeBar.setVisibility(View.VISIBLE);
        noticeAction.setVisibility(undo == null ? View.GONE : View.VISIBLE);
        noticeAction.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ticket = Ticket.fromJson(undo);
                rebuildPaper();
                hideNotice();
            }
        });
        main.removeCallbacks(hideNotice);
        main.postDelayed(hideNotice, 7000);
    }

    private final Runnable hideNotice = new Runnable() {
        @Override public void run() { noticeBar.setVisibility(View.GONE); }
    };

    private void hideNotice() { hideNotice.run(); }

    private void showMenu(View anchor) {
        PopupMenu m = new PopupMenu(this, anchor);
        m.getMenu().add(Menu.NONE, 1, 1, R.string.menu_ia);
        m.getMenu().add(Menu.NONE, 2, 2, R.string.menu_settings);
        m.getMenu().add(Menu.NONE, 3, 3, R.string.menu_diagnostic);
        m.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            @Override public boolean onMenuItemClick(MenuItem item) {
                if (item.getItemId() == 2) showSettings();
                else if (item.getItemId() == 3) Diagnostic.show(MainActivity.this);
                else vignettes.configure();
                return true;
            }
        });
        m.show();
    }

    private void showSettings() {
        LinearLayout l = ui.column();
        l.setPadding(ui.dp(24), ui.dp(12), ui.dp(24), 0);
        l.addView(ui.label(getString(R.string.settings_feed), 15, R.color.on_panel));
        l.addView(ui.slider(R.string.settings_lines, 0, 12, 1, prefs.feedLines(), new Ui.OnValue() {
            @Override public void set(int v) { prefs.setFeedLines(v); }
        }));
        l.addView(ui.toggle(R.string.settings_slow, prefs.slow(), new Ui.OnValue() {
            @Override public void set(int v) { prefs.setSlow(v == 1); }
        }), ui.full(8));
        l.addView(ui.label(getString(R.string.settings_about), 13, R.color.on_panel_soft), ui.full(18));
        new AlertDialog.Builder(this).setTitle(R.string.menu_settings).setView(l)
                .setPositiveButton(R.string.close, null).show();
    }

    // ---- Importation

    private void pickImage() {
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "application/pdf"})
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), REQ_PICK);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == REQ_BLUETOOTH) {
            Runnable next = afterBluetooth;
            afterBluetooth = null;
            if (result == RESULT_OK && next != null) next.run();
        }
        if (request == REQ_PICK && result == RESULT_OK && data != null) {
            List<Uri> uris = new ArrayList<>();
            ClipData clip = data.getClipData();
            if (clip != null) for (int i = 0; i < clip.getItemCount(); i++) uris.add(clip.getItemAt(i).getUri());
            else if (data.getData() != null) uris.add(data.getData());
            importAll(uris);
        }
    }

    /** Contenu partagé depuis une autre application. */
    @SuppressWarnings("deprecation")
    private void receive(Intent intent) {
        if (intent == null || (intent.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return;
        List<Uri> uris = new ArrayList<>();
        if (Intent.ACTION_SEND.equals(intent.getAction())) {
            Uri uri = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            CharSequence text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
            if (uri != null) uris.add(uri);
            else if (text != null && text.toString().trim().length() > 0) {
                Block b = new Block(Block.Type.TEXT);
                b.text = text.toString().trim();
                insert(b, ticket.blocks.size(), false);
            }
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(intent.getAction())) {
            List<Uri> many = intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (many != null) uris.addAll(many);
        }
        importAll(uris);
    }

    private void importAll(final List<Uri> uris) {
        if (uris.isEmpty()) return;
        notice(R.string.importing, null);
        renderThread.execute(new Runnable() {
            @Override public void run() {
                final List<Block> blocks = new ArrayList<>();
                boolean failed = false;
                for (Uri u : uris) {
                    try {
                        blocks.addAll(images.importUri(u));
                    } catch (IOException | OutOfMemoryError e) {
                        failed = true;
                    }
                }
                final boolean anyFailed = failed;
                main.post(new Runnable() {
                    @Override public void run() {
                        if (isDestroyed()) return;
                        for (Block b : blocks) insert(b, ticket.blocks.size(), false);
                        prefs.setTicket(ticket.toJson());
                        if (anyFailed) notice(R.string.import_failed, null);
                        else hideNotice();
                        if (blocks.size() == 1) edit(blocks.get(0));
                    }
                });
            }
        });
    }

    // ---- Imprimante

    private void refreshChip() {
        if (prefs.printerAddress() == null) {
            chip.setText(R.string.printer_none);
            return;
        }
        String name = prefs.printerModel().label.replace("Phomemo ", "");
        if (printerStatus != null && printerStatus.batteryPercent != null)
            name = getString(R.string.printer_battery, name, printerStatus.batteryPercent);
        chip.setText(name);
    }

    private void showPrinter() {
        new AlertDialog.Builder(this).setTitle(PrinterDialog.describe(this, prefs.printerModel()))
                .setMessage(printerStatus == null ? "" : describeStatus(printerStatus))
                .setPositiveButton(R.string.printer_check, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) { checkPrinter(); }
                })
                .setNeutralButton(R.string.printer_change, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) { choosePrinter(null); }
                })
                .setNegativeButton(R.string.close, null).show();
    }

    private String describeStatus(PrinterStatus s) {
        String unknown = getString(R.string.state_unknown);
        if (s.batteryPercent == null && s.paperPresent == null && s.firmware == null)
            return getString(R.string.printer_connected_no_state);
        return getString(R.string.printer_state,
                s.batteryPercent == null ? unknown : s.batteryPercent + " %",
                s.paperPresent == null ? unknown
                        : getString(s.paperPresent ? R.string.state_paper_ok : R.string.state_paper_out),
                s.coverClosed == null ? unknown
                        : getString(s.coverClosed ? R.string.state_cover_closed : R.string.state_cover_open),
                s.firmware == null ? unknown : s.firmware);
    }

    /** Choisit l'imprimante, puis exécute {@code next} s'il y en a un. */
    private void choosePrinter(final Runnable next) {
        withBluetooth(new Runnable() {
            @Override public void run() {
                new PrinterDialog(MainActivity.this, adapter, new PrinterDialog.OnChosen() {
                    @Override public void onChosen(String address, PrinterModel model) {
                        boolean resized = model.widthDots != prefs.printerModel().widthDots;
                        prefs.setPrinter(address, model);
                        printerStatus = null;
                        refreshChip();
                        if (resized) rebuildPaper();
                        if (next == null) checkPrinter();
                        else if (resized) runAfterRender(next);
                        else next.run();
                    }
                    @Override public void onSearchFailed() {
                        error(new PrintException(R.string.err_not_found), null);
                    }
                }).show();
            }
        });
    }

    private void runAfterRender(final Runnable next) {
        renderThread.execute(new Runnable() {
            @Override public void run() { main.post(next); }
        });
    }

    private PrintController.Request request() {
        PrintController.Request r = new PrintController.Request();
        r.model = prefs.printerModel();
        r.address = prefs.printerAddress();
        r.copies = copies;
        r.feedLines = prefs.feedLines();
        r.extraDelayMs = prefs.slow() ? 30 : 0;
        return r;
    }

    private void checkPrinter() {
        withBluetooth(new Runnable() {
            @Override public void run() {
                launch(request(), new Runnable() {
                    @Override public void run() { checkPrinter(); }
                });
            }
        });
    }

    private void print(final boolean force) {
        if (ticket.blocks.isEmpty()) {
            notice(R.string.empty_title, null);
            return;
        }
        // Laisse finir les rendus en cours pour imprimer exactement ce qui est affiché.
        runAfterRender(new Runnable() {
            @Override public void run() { printNow(force); }
        });
    }

    private void printNow(final boolean force) {
        if (printing.isBusy() || isDestroyed()) return;
        List<MonoImage> parts = new ArrayList<>();
        int rows = 0;
        for (Block b : ticket.blocks) {
            Rendered r = rendered.get(b);
            if (r == null || r.ink == null) {
                notice(R.string.fix_blocks, null);
                return;
            }
            parts.add(r.ink);
            rows += r.ink.height;
        }
        if (rows > MAX_ROWS) {
            notice(R.string.ticket_too_long, null);
            return;
        }
        if (prefs.printerAddress() == null) {
            choosePrinter(new Runnable() {
                @Override public void run() { printNow(force); }
            });
            return;
        }
        final PrintController.Request r = request();
        r.image = BlockRenderer.join(parts, r.model.widthDots);
        r.force = force;
        withBluetooth(new Runnable() {
            @Override public void run() {
                launch(r, new Runnable() {
                    @Override public void run() { MainActivity.this.print(false); }
                });
            }
        });
    }

    private void launch(final PrintController.Request r, final Runnable retry) {
        if (printing.isBusy()) return;
        hideNotice();
        busy(true);
        printing.start(r, new PrintController.Listener() {
            @Override public void onStep(int messageRes, int percent) {
                stepLabel.setText(messageRes);
                progress.setIndeterminate(percent < 0);
                if (percent >= 0) progress.setProgress(percent);
            }
            @Override public void onStatus(PrinterStatus s) {
                printerStatus = s;
                refreshChip();
            }
            @Override public void onDone(PrintJob.Result result) {
                if (isDestroyed()) return;
                busy(false);
                if (r.image == null) {
                    if (result == null) showPrinter();
                } else if (result == PrintJob.Result.FINISHED) notice(R.string.result_done, null);
                else if (result == PrintJob.Result.CANCELLED) notice(R.string.result_cancelled, null);
                else notice(R.string.result_unconfirmed, null);
            }
            @Override public void onError(PrintException e) {
                if (isDestroyed()) return;
                busy(false);
                error(e, retry);
            }
        });
    }

    private void busy(boolean on) {
        idleBar.setVisibility(on ? View.GONE : View.VISIBLE);
        busyBar.setVisibility(on ? View.VISIBLE : View.GONE);
        // Android peut couper le Bluetooth d'une application mise en veille au milieu d'un ticket.
        if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    private void error(PrintException e, final Runnable retry) {
        AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle(R.string.error_title)
                .setMessage(e.messageRes).setNegativeButton(R.string.close, null);
        if (retry != null) b.setPositiveButton(R.string.retry, new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int i) { retry.run(); }
        });
        if (e.canForce) b.setNeutralButton(R.string.print_anyway, new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int i) { print(true); }
        });
        else b.setNeutralButton(R.string.menu_diagnostic, new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int i) { Diagnostic.show(MainActivity.this); }
        });
        b.show();
    }

    // ---- Autorisations et Bluetooth

    private static String[] permissions() {
        return Build.VERSION.SDK_INT >= 31
                ? new String[]{Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT}
                : new String[]{Manifest.permission.ACCESS_FINE_LOCATION};
    }

    @SuppressLint("MissingPermission")
    private void withBluetooth(Runnable next) {
        if (adapter == null) {
            error(new PrintException(R.string.err_no_bluetooth), null);
            return;
        }
        for (String p : permissions()) {
            if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) {
                afterBluetooth = next;
                requestPermissions(permissions(), REQ_PERMISSION);
                return;
            }
        }
        if (!adapter.isEnabled()) {
            afterBluetooth = next;
            startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE), REQ_BLUETOOTH);
            return;
        }
        if (Build.VERSION.SDK_INT < 31) {
            LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
            if (lm != null && !lm.isLocationEnabled()) {
                settingsDialog(R.string.err_location, new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
                return;
            }
        }
        next.run();
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] names, int[] results) {
        super.onRequestPermissionsResult(request, names, results);
        if (request != REQ_PERMISSION) return;
        Runnable next = afterBluetooth;
        afterBluetooth = null;
        boolean ok = results.length > 0;
        for (int r : results) ok &= r == PackageManager.PERMISSION_GRANTED;
        if (ok && next != null) withBluetooth(next);
        else if (!ok) settingsDialog(R.string.err_permission,
                new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", getPackageName(), null)));
    }

    private void settingsDialog(int message, final Intent settings) {
        new AlertDialog.Builder(this).setTitle(R.string.error_title).setMessage(message)
                .setNegativeButton(R.string.close, null)
                .setPositiveButton(R.string.open_settings, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) { startActivity(settings); }
                }).show();
    }
}
