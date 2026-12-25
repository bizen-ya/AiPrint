package org.bizen.aiprint.ui;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import org.bizen.aiprint.R;
import org.bizen.aiprint.creation.Creation;
import org.bizen.aiprint.creation.Element;
import org.bizen.aiprint.creation.Fonts;
import org.bizen.aiprint.creation.IconIndex;
import org.bizen.aiprint.printer.MonoImage;

/** Mode créatif : icônes et textes posés librement sur une page. */
public final class CreationActivity extends Activity implements PageView.Listener, PrintFlow.Host {
    /** Présent quand l'écran est ouvert depuis le mode enfant, qui garde sa propre page. */
    static final String FROM_KIDS = "enfant";
    private static final int MAX_UNDO = 40, MAX_ELEMENTS = 80;
    private static final int[] GROUPS = {R.string.icons_faces, R.string.icons_people, R.string.icons_nature,
            R.string.icons_food, R.string.icons_travel, R.string.icons_play, R.string.icons_things, R.string.icons_signs};

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Deque<String> undo = new ArrayDeque<>();
    private Ui ui;
    private Prefs prefs;
    private PrintFlow printing;
    private boolean kids;
    private Creation page;
    /** État avant la prochaine modification, pour « Annuler ». */
    private String before;
    private String lastFont = Fonts.IDS[0];
    private int lastGroup;

    private PageView view;
    private LinearLayout tools;
    private TextView hint;
    private View undoButton;
    private LinearLayout idleBar, busyBar;
    private TextView stepLabel;
    private ProgressBar progress;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        ui = new Ui(this);
        prefs = new Prefs(this);
        kids = getIntent().getBooleanExtra(FROM_KIDS, false);
        printing = new PrintFlow(this, prefs, this);
        page = Creation.fromJson(prefs.creation(kids));
        before = page.toJson();
        setContentView(build());
        view.setPage(page);
        refresh();
    }

    @Override protected void onPause() {
        super.onPause();
        prefs.setCreation(kids, page.toJson());
    }

    @Override protected void onDestroy() {
        printing.cancel();
        super.onDestroy();
    }

    // ---- Construction de l'écran

    private View build() {
        LinearLayout root = ui.column();
        LinearLayout bar = ui.row();
        bar.setBackgroundColor(ui.color(R.color.panel));
        bar.setPadding(ui.dp(4), ui.dp(4), ui.dp(8), ui.dp(4));
        View back = ui.icon(R.drawable.ic_back, R.string.kids_back, R.color.on_panel);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { if (!printing.isBusy()) finish(); }
        });
        bar.addView(back);
        TextView title = ui.label(getString(R.string.creation_title), 20, R.color.on_panel);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setPadding(ui.dp(8), 0, 0, 0);
        title.setMaxLines(1);
        bar.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        undoButton = ui.icon(R.drawable.ic_undo, R.string.creation_undo, R.color.on_panel);
        undoButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { undo(); }
        });
        bar.addView(undoButton);
        TextView fresh = ui.button(R.string.creation_new, false);
        fresh.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (page.elements.isEmpty() || printing.isBusy()) return;
                page = new Creation();
                view.setPage(page);
                onEdited();
                hint(R.string.creation_cleared);
            }
        });
        bar.addView(fresh);
        root.addView(bar);

        view = new PageView(this, this);
        view.setContentDescription(getString(R.string.creation_title));
        root.addView(view, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        LinearLayout bottom = ui.column();
        bottom.setBackgroundColor(ui.color(R.color.panel));
        bottom.setPadding(ui.dp(8), ui.dp(4), ui.dp(8), ui.dp(12));
        android.widget.FrameLayout slot = new android.widget.FrameLayout(this);
        hint = ui.label("", 14, R.color.on_panel_soft);
        hint.setGravity(Gravity.CENTER);
        slot.addView(hint, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(52)));
        tools = tools();
        slot.addView(tools, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(52)));
        bottom.addView(slot);
        bottom.addView(addBar());
        bottom.addView(idleBar(), ui.full(6));
        bottom.addView(busyBar(), ui.full(6));
        root.addView(bottom);
        return root;
    }

    private abstract class Tool implements View.OnClickListener {
        abstract void apply(Element e);

        @Override public void onClick(View v) {
            Element e = view.selected();
            if (e == null || printing.isBusy()) return;
            apply(e);
            view.place();
            onEdited();
        }
    }

    private LinearLayout tools() {
        LinearLayout l = ui.row();
        tool(l, R.drawable.ic_edit, R.string.tool_edit, R.color.accent, new View.OnClickListener() {
            @Override public void onClick(View v) { if (view.selected() != null) onOpen(view.selected()); }
        });
        tool(l, R.drawable.ic_minus, R.string.tool_smaller, R.color.on_panel, new Tool() {
            @Override void apply(Element e) { e.resize(e.size / 1.15f); }
        });
        tool(l, R.drawable.ic_plus, R.string.tool_bigger, R.color.on_panel, new Tool() {
            @Override void apply(Element e) { e.resize(e.size * 1.15f); }
        });
        tool(l, R.drawable.ic_rotate, R.string.rotate, R.color.on_panel, new Tool() {
            @Override void apply(Element e) { e.angle = (Math.round(e.angle / 45) * 45 + 45) % 360; }
        });
        tool(l, R.drawable.ic_style, R.string.tool_style, R.color.on_panel, new Tool() {
            @Override void apply(Element e) { e.style = (e.style + 1) % 3; }
        });
        tool(l, R.drawable.ic_mirror, R.string.tool_mirror, R.color.on_panel, new Tool() {
            @Override void apply(Element e) { e.mirrored = !e.mirrored; }
        });
        tool(l, R.drawable.ic_front, R.string.tool_front, R.color.on_panel, new Tool() {
            @Override void apply(Element e) { // tout devant, ou tout derrière s'il y est déjà
                boolean front = page.elements.indexOf(e) == page.elements.size() - 1;
                page.elements.remove(e);
                page.elements.add(front ? 0 : page.elements.size(), e);
            }
        });
        tool(l, R.drawable.ic_copy, R.string.duplicate, R.color.on_panel, new Tool() {
            @Override void apply(Element e) {
                Element twin = e.copy();
                twin.x = Math.min(Creation.WIDTH, e.x + 50);
                twin.y = Math.min(page.height, e.y + 50);
                add(twin);
            }
        });
        tool(l, R.drawable.ic_delete, R.string.delete, R.color.danger, new Tool() {
            @Override void apply(Element e) {
                page.elements.remove(e);
                view.select(null);
            }
        });
        return l;
    }

    private void tool(LinearLayout l, int icon, int name, int color, View.OnClickListener action) {
        ImageButton b = ui.icon(icon, name, color);
        b.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        b.setPadding(ui.dp(4), 0, ui.dp(4), 0);
        b.setOnClickListener(action);
        l.addView(b, new LinearLayout.LayoutParams(0, ui.dp(48), 1));
    }

    private View addBar() {
        LinearLayout l = ui.row();
        l.addView(wide(R.string.creation_icons, new View.OnClickListener() {
            @Override public void onClick(View v) { pickIcon(null); }
        }), cell(false));
        l.addView(wide(R.string.creation_text, new View.OnClickListener() {
            @Override public void onClick(View v) { editText(null); }
        }), cell(true));
        l.addView(wide(R.string.creation_frame, new View.OnClickListener() {
            @Override public void onClick(View v) {
                page.frame = (page.frame + 1) % Creation.FRAMES;
                view.place();
                onEdited();
            }
        }), cell(true));
        LinearLayout paper = ui.row();
        paper.setBackground(ui.round(R.color.field, 12));
        ImageButton shorter = ui.icon(R.drawable.ic_shorter, R.string.creation_shorter, R.color.accent);
        ImageButton longer = ui.icon(R.drawable.ic_longer, R.string.creation_longer, R.color.accent);
        shorter.setOnClickListener(height(-Creation.STEP));
        longer.setOnClickListener(height(Creation.STEP));
        shorter.setBackground(ui.touchable(R.color.field, 12));
        longer.setBackground(ui.touchable(R.color.field, 12));
        paper.addView(shorter, new LinearLayout.LayoutParams(0, ui.dp(48), 1));
        paper.addView(longer, new LinearLayout.LayoutParams(0, ui.dp(48), 1));
        l.addView(paper, cell(true));
        return l;
    }

    private View.OnClickListener height(final int change) {
        return new View.OnClickListener() {
            @Override public void onClick(View v) {
                page.setHeight(page.height + change);
                view.place();
                onEdited();
            }
        };
    }

    private TextView wide(int text, View.OnClickListener action) {
        TextView t = ui.button(text, false);
        t.setBackground(ui.touchable(R.color.field, 12));
        t.setPadding(ui.dp(4), 0, ui.dp(4), 0);
        t.setMaxLines(1);
        t.setAutoSizeTextTypeUniformWithConfiguration(9, 15, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        t.setOnClickListener(action);
        return t;
    }

    private LinearLayout.LayoutParams cell(boolean gap) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ui.dp(48), 1);
        if (gap) p.leftMargin = ui.dp(8);
        return p;
    }

    private View idleBar() {
        idleBar = ui.row();
        TextView print = ui.button(R.string.print, true);
        print.setMinHeight(ui.dp(52));
        print.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (page.elements.isEmpty() && page.frame == 0) {
                    hint(R.string.creation_empty);
                    return;
                }
                printing.print(new PrintFlow.Source() {
                    @Override public MonoImage image() {
                        return page.print(CreationActivity.this, prefs.printerModel().widthDots);
                    }
                }, 1);
            }
        });
        idleBar.addView(print, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        return idleBar;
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

    // ---- Modifications

    @Override public void onSelected(Element e) { if (tools != null) refresh(); }

    @Override public void onEdited() {
        String now = page.toJson();
        if (now.equals(before)) return;
        undo.push(before);
        if (undo.size() > MAX_UNDO) undo.removeLast();
        before = now;
        refresh();
    }

    @Override public void onOpen(Element e) {
        if (e.isIcon()) pickIcon(e);
        else editText(e);
    }

    private void undo() {
        if (undo.isEmpty() || printing.isBusy()) return;
        before = undo.pop();
        page = Creation.fromJson(before);
        view.setPage(page);
        refresh();
    }

    private void refresh() {
        boolean chosen = view.selected() != null;
        tools.setVisibility(chosen ? View.VISIBLE : View.INVISIBLE);
        hint.setVisibility(chosen ? View.INVISIBLE : View.VISIBLE);
        main.removeCallbacks(usualHint);
        usualHint.run();
        undoButton.setEnabled(!undo.isEmpty());
        undoButton.setAlpha(undo.isEmpty() ? 0.35f : 1f);
    }

    private final Runnable usualHint = new Runnable() {
        @Override public void run() {
            hint.setText(page.elements.isEmpty() ? R.string.creation_hint_empty : R.string.creation_hint);
        }
    };

    private void hint(int text) {
        view.select(null);
        hint.setText(text);
        main.removeCallbacks(usualHint);
        main.postDelayed(usualHint, 7000);
    }

    private void add(Element e) {
        if (page.elements.size() >= MAX_ELEMENTS) return;
        page.elements.add(e);
        view.select(e);
    }

    /** Pose un nouvel élément sous les autres, ou au milieu s'il n'y a plus de place. */
    private void drop(Element e) {
        float half = e.box(this).height() / 2, lowest = 20;
        for (Element o : page.elements) {
            RectF b = o.box(this);
            Matrix turn = new Matrix();
            turn.setRotate(o.angle);
            turn.mapRect(b);
            lowest = Math.max(lowest, o.y + b.bottom);
        }
        e.x = Creation.WIDTH / 2f;
        e.y = lowest + 16 + half;
        if (e.y + half > page.height - 16) e.y = page.height / 2f + 30 * (page.elements.size() % 4);
        add(e);
    }

    // ---- Choix d'une icône

    private Dialog sheet(View content) {
        Dialog d = new Dialog(this, R.style.Sheet);
        d.setContentView(content);
        WindowManager.LayoutParams p = d.getWindow().getAttributes();
        p.width = Math.min(getResources().getDisplayMetrics().widthPixels, ui.dp(640));
        p.height = Math.round(getResources().getDisplayMetrics().heightPixels * 0.86f);
        p.gravity = Gravity.BOTTOM;
        p.dimAmount = 0.4f;
        p.flags |= WindowManager.LayoutParams.FLAG_DIM_BEHIND;
        d.getWindow().setAttributes(p);
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
        return d;
    }

    private LinearLayout sheetBody() {
        LinearLayout l = ui.column();
        l.setBackground(ui.round(R.color.panel, 20));
        l.setPadding(ui.dp(14), ui.dp(14), ui.dp(14), ui.dp(8));
        return l;
    }

    private static final class IconAdapter extends BaseAdapter {
        private final Ui ui;
        private final Typeface font;
        List<IconIndex.Entry> entries;

        IconAdapter(Context c, List<IconIndex.Entry> entries) {
            ui = new Ui(c);
            font = org.bizen.aiprint.kids.KidsArt.iconFont(c);
            this.entries = entries;
        }

        @Override public int getCount() { return entries.size(); }
        @Override public Object getItem(int i) { return entries.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override public View getView(int i, View old, ViewGroup parent) {
            ImageView v = (ImageView) old;
            if (v == null) {
                v = new ImageView(ui.c);
                v.setPadding(ui.dp(9), ui.dp(9), ui.dp(9), ui.dp(9));
                v.setScaleType(ImageView.ScaleType.FIT_XY);
                v.setLayoutParams(new GridView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(62)));
            }
            v.setImageDrawable(new IconDrawable(font, entries.get(i).icon, ui.color(R.color.on_panel)));
            v.setContentDescription(entries.get(i).name);
            return v;
        }
    }

    private void pickIcon(final Element replaced) {
        if (printing.isBusy()) return;
        LinearLayout l = sheetBody();
        final EditText search = ui.field(R.string.icons_search, "", false);
        search.setSingleLine();
        l.addView(search);
        final LinearLayout tabs = ui.row();
        final IconAdapter adapter = new IconAdapter(this, IconIndex.group(this, lastGroup));
        final GridView grid = new GridView(this);
        final TextView none = ui.label(getString(R.string.icons_none), 15, R.color.on_panel_soft);
        for (int i = 0; i < GROUPS.length; i++) {
            final int group = i;
            TextView t = ui.label(getString(GROUPS[i]), 14, R.color.on_panel);
            t.setGravity(Gravity.CENTER);
            t.setPadding(ui.dp(14), 0, ui.dp(14), 0);
            t.setAccessibilityDelegate(new Ui.ButtonRole());
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    lastGroup = group;
                    if (search.length() > 0) search.setText(""); // relance l'affichage
                    else showIcons(adapter, grid, tabs, none, "");
                }
            });
            tabs.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ui.dp(44)));
        }
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.addView(tabs);
        l.addView(scroll, ui.full(8));
        none.setGravity(Gravity.CENTER);
        l.addView(none, ui.full(20));
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setColumnWidth(ui.dp(60));
        grid.setAdapter(adapter);
        l.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { showIcons(adapter, grid, tabs, none, s.toString()); }
        });
        showIcons(adapter, grid, tabs, none, "");
        final Dialog d = sheet(l);
        grid.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> parent, View v, int i, long id) {
                String icon = adapter.entries.get(i).icon;
                d.dismiss();
                if (replaced != null) replaced.text = icon;
                else drop(Element.icon(icon, 0, 0));
                view.place();
                onEdited();
            }
        });
        d.show();
    }

    private void showIcons(IconAdapter adapter, GridView grid, LinearLayout tabs, View none, String typed) {
        boolean searching = !typed.trim().isEmpty();
        adapter.entries = searching ? IconIndex.search(this, typed) : IconIndex.group(this, lastGroup);
        adapter.notifyDataSetChanged();
        grid.setSelection(0);
        none.setVisibility(adapter.entries.isEmpty() ? View.VISIBLE : View.GONE);
        for (int i = 0; i < tabs.getChildCount(); i++) {
            TextView t = (TextView) tabs.getChildAt(i);
            boolean on = !searching && i == lastGroup;
            t.setSelected(on);
            t.setBackground(on ? ui.round(R.color.accent, 22) : null);
            t.setTextColor(ui.color(on ? R.color.on_accent : R.color.on_panel));
        }
    }

    // ---- Écriture d'un texte

    private void editText(final Element edited) {
        if (printing.isBusy()) return;
        final String[] font = {edited == null ? lastFont : edited.font};
        LinearLayout l = sheetBody();
        LinearLayout top = ui.row();
        final EditText field = ui.field(R.string.hint_text, edited == null ? "" : edited.text, true);
        field.setMinLines(1);
        field.setMaxLines(3);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(200)});
        top.addView(field, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView ok = ui.button(R.string.kids_ok, true);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.leftMargin = ui.dp(10);
        top.addView(ok, p);
        l.addView(top);
        final BaseAdapter fonts = new BaseAdapter() {
            @Override public int getCount() { return Fonts.IDS.length; }
            @Override public Object getItem(int i) { return Fonts.IDS[i]; }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View old, ViewGroup parent) {
                TextView t = (TextView) old;
                if (t == null) {
                    t = ui.label("", 28, R.color.on_panel);
                    t.setSingleLine();
                    t.setGravity(Gravity.CENTER_VERTICAL);
                    t.setPadding(ui.dp(14), 0, ui.dp(14), 0);
                    t.setLayoutParams(new ListView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(64)));
                }
                boolean on = Fonts.IDS[i].equals(font[0]);
                String typed = field.getText().toString().trim();
                t.setTypeface(Fonts.get(CreationActivity.this, Fonts.IDS[i]));
                t.setText(typed.isEmpty() ? getString(R.string.creation_sample) : typed.replace('\n', ' '));
                t.setBackground(on ? ui.round(R.color.accent, 12) : null);
                t.setTextColor(ui.color(on ? R.color.on_accent : R.color.on_panel));
                return t;
            }
        };
        ListView list = new ListView(this);
        list.setDivider(null);
        list.setAdapter(fonts);
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> parent, View v, int i, long id) {
                font[0] = Fonts.IDS[i];
                fonts.notifyDataSetChanged();
            }
        });
        for (int i = 0; i < Fonts.IDS.length; i++) if (Fonts.IDS[i].equals(font[0])) list.setSelection(i);
        l.addView(ui.label(getString(R.string.creation_fonts), 14, R.color.on_panel_soft), ui.full(12));
        LinearLayout.LayoutParams rest = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        rest.topMargin = ui.dp(4);
        l.addView(list, rest);
        field.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { fonts.notifyDataSetChanged(); }
        });
        final Dialog d = sheet(l);
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String typed = field.getText().toString().trim();
                if (typed.isEmpty()) {
                    field.setError(getString(R.string.hint_text));
                    return;
                }
                d.dismiss();
                lastFont = font[0];
                if (edited != null) {
                    edited.text = typed;
                    edited.font = font[0];
                } else {
                    Element e = Element.text(typed, font[0], 0, 0);
                    float width = e.box(CreationActivity.this).width();
                    if (width > 500) e.resize(e.size * 500 / width);
                    drop(e);
                }
                view.place();
                onEdited();
            }
        });
        if (edited == null) {
            d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                    | WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
            field.requestFocus();
        }
        d.show();
    }

    // ---- Impression

    @Override public void onBusy(boolean on) {
        idleBar.setVisibility(on ? View.GONE : View.VISIBLE);
        busyBar.setVisibility(on ? View.VISIBLE : View.GONE);
    }

    @Override public void onStep(int messageRes, int percent) {
        stepLabel.setText(messageRes);
        progress.setIndeterminate(percent < 0);
        if (percent >= 0) progress.setProgress(percent);
    }

    @Override public void onMessage(int messageRes) { hint(messageRes); }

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
