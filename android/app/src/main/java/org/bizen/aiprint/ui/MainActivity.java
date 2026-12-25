package org.bizen.aiprint.ui;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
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
import org.bizen.aiprint.doc.Block;
import org.bizen.aiprint.doc.BlockRenderer;
import org.bizen.aiprint.doc.ImageStore;
import org.bizen.aiprint.doc.SharedText;
import org.bizen.aiprint.doc.Ticket;
import org.bizen.aiprint.ia.Pending;
import org.bizen.aiprint.kids.Gallery;
import org.bizen.aiprint.printer.MonoImage;
import org.bizen.aiprint.printer.PrinterModel;

/** L'écran unique : le ticket tel qu'il sortira, les éléments à ajouter, et l'impression. */
public final class MainActivity extends LocalizedActivity implements BlockSheet.Host, Vignettes.Host, PrintFlow.Host {
    private static final int REQ_PICK = 3;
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
    private PrintFlow printing;
    /** Largeur pour laquelle les aperçus sont calculés. */
    private int paperDots;
    private int copies = 1;

    private ScrollView scroll;
    private LinearLayout paper;
    private TextView empty, length, copiesLabel, chip, notice, noticeAction, stepLabel;
    private LinearLayout noticeBar, idleBar, busyBar;
    private ProgressBar progress;
    private BlockSheet sheet;
    private Vignettes vignettes;
    private Characters characters;
    private View newTicket, drawButton;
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
        printing = new PrintFlow(this, prefs, this);
        vignettes = new Vignettes(this, this, Pending.NORMAL);
        characters = new Characters(this, vignettes);
        vignettes.setCharacters(characters);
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
        // L'application se rouvre dans le dernier mode utilisé.
        if (prefs.kidsMode()) startActivity(new Intent(this, KidsActivity.class));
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
        length = ui.label("", 13, R.color.on_panel_soft);
        length.setGravity(Gravity.CENTER);
        desk.addView(length, ui.full(10));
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
        title.setMaxLines(1);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setAutoSizeTextTypeUniformWithConfiguration(10, 20, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        bar.addView(title, new LinearLayout.LayoutParams(0, ui.dp(40), 1));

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
                printing.showPrinter();
            }
        });
        bar.addView(chip);

        View gallery = ui.icon(R.drawable.ic_image, R.string.menu_images, R.color.on_panel);
        gallery.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openImages(); }
        });
        // Sur un petit écran en gros caractères, il reste l'entrée du menu.
        android.content.res.Configuration screen = getResources().getConfiguration();
        if (screen.screenWidthDp / screen.fontScale >= 340) bar.addView(gallery);
        final View menu = ui.icon(R.drawable.ic_menu, R.string.menu, R.color.on_panel);
        menu.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showMenu(menu); }
        });
        bar.addView(menu);
        return bar;
    }

    private void openImages() {
        if (!printing.isBusy()) startActivity(new Intent(this, ImagesActivity.class));
    }

    private View ticketBar() {
        LinearLayout bar = ui.row();
        bar.setBackgroundColor(ui.color(R.color.panel));
        bar.setPadding(ui.dp(12), 0, ui.dp(12), ui.dp(10));
        newTicket = barButton(R.string.menu_new, R.drawable.ic_plus);
        newTicket.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { newTicket(); }
        });
        bar.addView(newTicket, new LinearLayout.LayoutParams(0, ui.dp(48), 1.3f));
        View create = barButton(R.string.creation_title, R.drawable.ic_edit);
        create.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!printing.isBusy()) startActivity(new Intent(MainActivity.this, CreationActivity.class));
            }
        });
        LinearLayout.LayoutParams middle = new LinearLayout.LayoutParams(0, ui.dp(48), 1);
        middle.leftMargin = ui.dp(8);
        bar.addView(create, middle);
        View kids = barButton(R.string.kids_title, R.drawable.ic_smile);
        kids.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!printing.isBusy()) startActivity(new Intent(MainActivity.this, KidsActivity.class));
            }
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ui.dp(48), 1.15f);
        p.leftMargin = ui.dp(8);
        bar.addView(kids, p);
        return bar;
    }

    private View barButton(int text, int icon) {
        LinearLayout b = ui.row();
        b.setGravity(Gravity.CENTER);
        b.setPadding(ui.dp(4), 0, ui.dp(4), 0);
        b.setBackground(ui.touchable(R.color.field, 12));
        b.setAccessibilityDelegate(new Ui.ButtonRole());
        ImageView i = new ImageView(this);
        i.setImageResource(icon);
        i.setImageTintList(android.content.res.ColorStateList.valueOf(ui.color(R.color.accent)));
        b.addView(i, new LinearLayout.LayoutParams(ui.dp(20), ui.dp(20)));
        TextView t = ui.label(getString(text), 15, R.color.accent);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setPadding(ui.dp(5), 0, 0, 0);
        t.setMaxLines(1);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setAutoSizeTextTypeUniformWithConfiguration(7, 15, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        b.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ui.dp(28)));
        return b;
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

    @Override public void onVignetteProgress(String text, int minutes) {
        drawingBar.setVisibility(text == null ? View.GONE : View.VISIBLE);
        if (text != null) drawingLabel.setText(text);
    }

    @Override public void onVignetteReady(String file) { addImage(Pending.gallery(this, Pending.NORMAL), file, true); }

    /** Ajoute au ticket une image de la galerie. fresh : elle vient d'arriver, et sera proposée de nouveau si l'écran se ferme avant. */
    private void addImage(final Gallery gallery, final String file, final boolean fresh) {
        renderThread.execute(new Runnable() {
            @Override public void run() {
                Block block = null;
                try {
                    block = images.importDrawing(gallery.read(file));
                    block.text = gallery.description(file);
                    block.style = gallery.style(file);
                } catch (IOException | OutOfMemoryError e) {
                    // signalé ci-dessous
                }
                final Block ready = block;
                main.post(new Runnable() {
                    @Override public void run() {
                        if (isDestroyed()) {
                            if (fresh) vignettes.keepUnseen(file);
                            return;
                        }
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

    @Override public void onServerChanged() { drawButton.setAlpha(vignettes.isReady() ? 1 : 0.35f); }

    @Override public boolean canDraw() { return vignettes.isReady(); }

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
            if (type == null) drawButton = b;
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
            @Override public void onClick(View v) { print(); }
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
        paperDots = prefs.printerModel().widthDots;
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
        length.setVisibility(none ? View.GONE : View.VISIBLE);
        newTicket.setEnabled(!none);
        newTicket.setAlpha(none ? 0.4f : 1f);
        PrinterModel m = prefs.printerModel();
        int rows = 0;
        for (Block b : ticket.blocks) {
            Rendered r = rendered.get(b);
            if (r != null && r.ink != null) rows += r.ink.height + BlockRenderer.gap(m.widthDots);
        }
        length.setText(getString(R.string.paper_length,
                String.format(getResources().getConfiguration().getLocales().get(0), "%.1f", m.dotsToCm(rows))));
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

    @Override public void onToList(Block b) {
        int i = ticket.blocks.indexOf(b);
        if (i < 0) return;
        remove(b);
        insert(SharedText.toList(b), i, true);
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
        m.getMenu().add(Menu.NONE, 5, 0, R.string.menu_images);
        m.getMenu().add(Menu.NONE, 1, 1, R.string.menu_ia);
        m.getMenu().add(Menu.NONE, 2, 2, R.string.menu_settings);
        m.getMenu().add(Menu.NONE, 3, 3, R.string.menu_diagnostic);
        String english = getString(R.string.language_code).equals("en") ? "" : " (Language)";
        m.getMenu().add(Menu.NONE, 4, 4, getString(R.string.menu_language) + english);
        m.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            @Override public boolean onMenuItemClick(MenuItem item) {
                if (item.getItemId() == 2) showSettings();
                else if (item.getItemId() == 3) Diagnostic.show(MainActivity.this);
                else if (item.getItemId() == 4) chooseLanguage();
                else if (item.getItemId() == 5) openImages();
                else vignettes.configure();
                return true;
            }
        });
        m.show();
    }

    private void chooseLanguage() {
        if (printing.isBusy()) return;
        final String[] names = new String[LANGUAGES.length + 1];
        names[0] = getString(R.string.language_auto);
        int current = 0;
        for (int i = 0; i < LANGUAGES.length; i++) {
            names[i + 1] = LANGUAGE_NAMES[i];
            if (LANGUAGES[i].equals(prefs.language())) current = i + 1;
        }
        new AlertDialog.Builder(this).setTitle(R.string.menu_language)
                .setSingleChoiceItems(names, current, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) {
                        d.dismiss();
                        prefs.setLanguage(i == 0 ? null : LANGUAGES[i - 1]);
                        recreate();
                    }
                }).setNegativeButton(R.string.cancel, null).show();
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
        printing.onResult(request, result);
        characters.onResult(request, result, data);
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
        String image = intent.getStringExtra(ImagesActivity.IMAGE);
        if (image != null) {
            addImage(new Gallery(this, intent.getBooleanExtra(ImagesActivity.FROM_KIDS, false) ? Gallery.KIDS : Gallery.NORMAL), image, false);
            return;
        }
        List<Uri> uris = new ArrayList<>();
        if (Intent.ACTION_SEND.equals(intent.getAction())) {
            Uri uri = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            CharSequence text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
            if (uri != null) uris.add(uri);
            else if (text != null && text.toString().trim().length() > 0) {
                String subject = intent.getStringExtra(Intent.EXTRA_SUBJECT);
                if (subject == null) subject = intent.getStringExtra(Intent.EXTRA_TITLE);
                for (Block b : SharedText.blocks(subject, text.toString())) insert(b, ticket.blocks.size(), false);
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

    // ---- Impression

    private void refreshChip() {
        String name = printing.printerName();
        chip.setText(name == null ? getString(R.string.printer_none) : name);
    }

    private void runAfterRender(final Runnable next) {
        renderThread.execute(new Runnable() {
            @Override public void run() { main.post(next); }
        });
    }

    private void print() {
        if (ticket.blocks.isEmpty()) {
            notice(R.string.empty_title, null);
            return;
        }
        // Laisse finir les rendus en cours pour imprimer exactement ce qui est affiché.
        runAfterRender(new Runnable() {
            @Override public void run() {
                if (!isDestroyed() && compose() != null) printing.print(new PrintFlow.Source() {
                    @Override public MonoImage image() { return compose(); }
                }, copies);
            }
        });
    }

    /** Le ticket entier, ou null après avoir expliqué ce qui empêche de l'imprimer. */
    private MonoImage compose() {
        int width = prefs.printerModel().widthDots;
        List<MonoImage> parts = new ArrayList<>();
        int rows = 0;
        for (Block b : ticket.blocks) {
            Rendered r = rendered.get(b);
            if (r == null || r.ink == null) {
                notice(R.string.fix_blocks, null);
                return null;
            }
            if (r.ink.width != width) { // l'imprimante vient de changer, l'aperçu se refait
                notice(R.string.preview_updating, null);
                return null;
            }
            parts.add(r.ink);
            rows += r.ink.height;
        }
        if (rows > MAX_ROWS) {
            notice(R.string.ticket_too_long, null);
            return null;
        }
        return BlockRenderer.join(parts, width);
    }

    @Override public void onStep(int messageRes, int percent) {
        stepLabel.setText(messageRes);
        progress.setIndeterminate(percent < 0);
        if (percent >= 0) progress.setProgress(percent);
    }

    @Override public void onMessage(int messageRes) { notice(messageRes, null); }

    @Override public void onPrinterChanged() {
        refreshChip();
        int width = prefs.printerModel().widthDots;
        if (width != paperDots) rebuildPaper();
    }

    @Override public void onBusy(boolean on) {
        if (on) hideNotice();
        idleBar.setVisibility(on ? View.GONE : View.VISIBLE);
        busyBar.setVisibility(on ? View.VISIBLE : View.GONE);
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] names, int[] results) {
        super.onRequestPermissionsResult(request, names, results);
        printing.onPermissions(request, results);
    }
}
