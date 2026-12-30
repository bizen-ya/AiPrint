package org.bizen.aiprint.ui;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.bizen.aiprint.R;
import org.bizen.aiprint.doc.BlockRenderer;
import org.bizen.aiprint.ia.DrawingClient;
import org.bizen.aiprint.ia.Pending;
import org.bizen.aiprint.kids.Catalog;
import org.bizen.aiprint.kids.Fresco;
import org.bizen.aiprint.kids.Gallery;
import org.bizen.aiprint.kids.KidsArt;
import org.bizen.aiprint.kids.Names;
import org.bizen.aiprint.printer.MonoImage;

/** Mode enfant : des dessins à choisir, des mots à combiner, et rien à régler. */
public final class KidsActivity extends LocalizedActivity implements PrintFlow.Host, Vignettes.Host {
    private static final int INK = 0xFF1B1D22;
    private static final int REQ_CAMERA = 13, REQ_GALLERY = 14;
    /** Onglets : créer, dessins, activités, mes dessins. */
    private static final String[] TAB_ICONS = {"🪄", "🎨", "🎲", "💖"};
    private static final int[] AGES = {R.string.kids_age_young, R.string.kids_age_middle, R.string.kids_age_old};
    private static final int[] TAB_NAMES = {R.string.kids_tab_create, R.string.kids_tab_draw, R.string.kids_tab_play, R.string.kids_gallery};

    /** Un écran, qu'on peut reconstruire quand la tablette tourne. */
    private abstract static class Screen {
        final String title;

        Screen(String title) { this.title = title; }

        /** Met à jour les boutons, sans reconstruire l'écran. */
        void refresh() { }

        abstract View build();
    }

    /** Une page à imprimer. */
    private abstract static class Sheet {
        /** Vrai si un autre tirage donne une autre page. */
        boolean varies = true;
        /** Premier tirage, ou -1 pour le hasard. */
        long first = -1;
        /** Page couchée, plus large que haute, à tourner pour l'imprimer. */
        boolean flat;
        /** Dessin de la galerie, que l'on peut supprimer. */
        String file;
        /** Recommence avec une autre photo. */
        View.OnClickListener retake;
        int[] formats = {R.string.kids_format_big, R.string.kids_format_small, R.string.kids_format_card};

        abstract MonoImage draw(KidsArt art, long seed);
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService renderThread = Executors.newSingleThreadExecutor();
    private final Deque<Screen> stack = new ArrayDeque<>();
    private final Random random = new Random();
    private Ui ui;
    private Prefs prefs;
    private Gallery gallery;
    private PrintFlow printing;
    private Vignettes vignettes;
    private Characters characters;
    private PhotoSource<Bitmap> photos;
    private Screen photo;
    private int photoFrame = 1;

    private ViewGroup body;
    private LinearLayout nav, profile;
    private int tab;
    private TextView title, waitLabel, waitAction;
    private View back, exit, waitWheel;
    private LinearLayout waitBar;
    /** Vrai quand la barre montre un simple message, qui disparaît tout seul. */
    private boolean messageShown;
    /** Dernière page affichée : c'est elle qui s'imprime. */
    private MonoImage page;
    private int pageVersion;

    // Mots choisis
    private final List<Catalog.Word> who = new ArrayList<>(), with = new ArrayList<>();
    private Catalog.Word how, where;
    private int drawStyle, frescoLength = 1, step;
    private View heroBanner;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        ui = new Ui(this);
        prefs = new Prefs(this);
        gallery = new Gallery(this, Gallery.KIDS);
        printing = new PrintFlow(this, prefs, this);
        vignettes = new Vignettes(this, this, Pending.KIDS);
        characters = new Characters(this, vignettes);
        photos = new PhotoSource<Bitmap>(this, REQ_CAMERA, REQ_GALLERY) {
            @Override Bitmap prepare(ImageDecoder.Source source) throws java.io.IOException { return decode(source, 1152); }
            @Override void ready(Bitmap b) {
                if (b == null) {
                    say(R.string.import_failed);
                    return;
                }
                if (photo != null && stack.peek() == photo) stack.pop();
                photo = photo(b);
                open(photo);
            }
            @Override void unavailable() { say(R.string.hero_no_camera); }
        };
        prefs.setKidsMode(true);
        setContentView(frame());
        open(tab(0));
        String ready = state == null ? getIntent().getStringExtra(ImagesActivity.IMAGE) : null;
        if (ready != null && gallery.files().contains(ready)) { // ouvert depuis l'annonce
            vignettes.seen();
            open(saved(ready));
        }
    }

    @Override protected void onResume() {
        super.onResume();
        vignettes.resume();
    }

    @Override protected void onPause() {
        super.onPause();
        vignettes.pause();
    }

    @Override protected void onDestroy() {
        printing.cancel();
        vignettes.close();
        renderThread.shutdown();
        super.onDestroy();
    }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        show();
    }

    // ---- Cadre et navigation

    private View frame() {
        LinearLayout root = ui.column();
        LinearLayout bar = ui.row();
        bar.setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(6));
        back = ui.icon(R.drawable.ic_back, R.string.kids_back, R.color.on_panel);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(ui.dp(56), ui.dp(56));
        bp.rightMargin = ui.dp(14);
        back.setLayoutParams(bp);
        back.setBackground(ui.touchable(R.color.panel, 28));
        ui.shadow(back, 1.5f);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { goBack(); }
        });
        bar.addView(back);
        title = ui.title("", 28);
        title.setMaxLines(3);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setAutoSizeTextTypeUniformWithConfiguration(12, 28, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        bar.addView(title, new LinearLayout.LayoutParams(0, ui.dp(64), 1));
        profile = ui.row();
        profile.setPadding(ui.dp(5), ui.dp(5), ui.dp(5), ui.dp(5));
        profile.setBackground(ui.touchable(R.color.panel, 24));
        profile.setAccessibilityDelegate(new Ui.ButtonRole());
        profile.setTooltipText(getString(R.string.kids_profile));
        profile.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { editProfile(); }
        });
        TextView letter = ui.label("", 18, R.color.mark4);
        letter.setTypeface(ui.black());
        letter.setGravity(Gravity.CENTER);
        letter.setBackground(ui.round(R.color.swatch4, 19));
        profile.addView(letter, new LinearLayout.LayoutParams(ui.dp(38), ui.dp(38)));
        TextView who = ui.label("", 15, R.color.on_panel);
        who.setTypeface(ui.bold());
        who.setPadding(ui.dp(10), 0, ui.dp(12), 0);
        profile.addView(who);
        bar.addView(profile);
        exit = ui.button(R.string.kids_exit, false);
        exit.setBackground(ui.touchable(R.color.panel, 24));
        ((TextView) exit).setTextSize(14);
        ((TextView) exit).setTextColor(ui.color(R.color.on_panel_soft));
        exit.setPadding(ui.dp(14), 0, ui.dp(14), 0);
        exit.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { leave(); }
        });
        LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ep.leftMargin = ui.dp(8);
        bar.addView(exit, ep);
        root.addView(bar);

        body = new android.widget.FrameLayout(this);
        root.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        waitBar = ui.row();
        waitBar.setPadding(ui.dp(16), ui.dp(6), ui.dp(8), ui.dp(6));
        waitBar.setMinimumHeight(ui.dp(60));
        ProgressBar wheel = new ProgressBar(this);
        wheel.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(ui.color(R.color.on_notice_action)));
        waitWheel = wheel;
        waitBar.addView(waitWheel, new LinearLayout.LayoutParams(ui.dp(28), ui.dp(28)));
        waitLabel = ui.label("", 16, R.color.on_notice);
        waitLabel.setTypeface(ui.bold());
        waitLabel.setPadding(ui.dp(12), ui.dp(6), ui.dp(8), ui.dp(6));
        waitBar.addView(waitLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        waitAction = ui.button(R.string.kids_see, true);
        waitBar.addView(waitAction);
        waitBar.setVisibility(View.GONE);
        root.addView(waitBar, ui.floating(waitBar));

        nav = ui.row();
        ui.sheet(nav);
        nav.setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(10));
        nav.setGravity(Gravity.CENTER);
        for (int i = 0; i < TAB_NAMES.length; i++) {
            final int index = i;
            LinearLayout t = ui.column();
            t.setGravity(Gravity.CENTER);
            t.setAccessibilityDelegate(new Ui.ButtonRole());
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { choose(index); }
            });
            ImageView icon = new ImageView(this);
            icon.setPadding(ui.dp(18), ui.dp(5), ui.dp(18), ui.dp(5));
            t.addView(icon, new LinearLayout.LayoutParams(ui.dp(68), ui.dp(40)));
            TextView name = ui.label(getString(TAB_NAMES[i]), 14, R.color.on_panel_soft);
            name.setGravity(Gravity.CENTER);
            name.setMaxLines(1);
            name.setAutoSizeTextTypeUniformWithConfiguration(9, 14, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            LinearLayout.LayoutParams np = ui.full(3);
            np.height = ui.dp(22);
            t.addView(name, np);
            nav.addView(t, new LinearLayout.LayoutParams(Math.min(ui.dp(150), (getResources().getDisplayMetrics().widthPixels - ui.dp(16)) / 4),
                    ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        root.addView(nav);
        return root;
    }

    /** Change d'onglet, en oubliant les écrans ouverts dans le précédent. */
    private void choose(int index) {
        if (printing.isBusy()) return;
        if (messageShown) hide.run();
        tab = index;
        stack.clear();
        stack.push(tab(index));
        show();
    }

    private Screen tab(int index) { return index == 0 ? create() : index == 1 ? themes() : index == 2 ? activities() : gallery(); }

    private void paintTabs() {
        for (int i = 0; i < nav.getChildCount(); i++) {
            ViewGroup t = (ViewGroup) nav.getChildAt(i);
            boolean on = i == tab;
            t.setSelected(on);
            ImageView icon = (ImageView) t.getChildAt(0);
            icon.setBackground(on ? ui.round(R.color.primary, 20) : null);
            icon.setImageDrawable(new IconDrawable(KidsArt.iconFont(this), TAB_ICONS[i], ui.color(on ? R.color.on_primary : R.color.on_panel_soft)));
            TextView name = (TextView) t.getChildAt(1);
            name.setTextColor(ui.color(on ? R.color.on_panel : R.color.on_panel_soft));
            name.setTypeface(on ? ui.black() : ui.bold());
        }
    }

    private void open(Screen s) {
        if (messageShown) hide.run();
        stack.push(s);
        show();
    }

    private void show() {
        Screen s = stack.peek();
        pageVersion++;
        page = null;
        body.removeAllViews();
        body.addView(s.build());
        title.setText(s.title);
        back.setVisibility(stack.size() > 1 ? View.VISIBLE : View.GONE);
        exit.setVisibility(stack.size() > 1 ? View.GONE : View.VISIBLE);
        nav.setVisibility(stack.size() > 1 ? View.GONE : View.VISIBLE);
        paintTabs();
        paintProfile();
        body.getChildAt(0).setAlpha(0);
        body.getChildAt(0).animate().alpha(1).setDuration(140);
    }

    private void goBack() {
        if (printing.isBusy()) return;
        if (stack.size() < 2) {
            if (tab == 0) leave();
            else choose(0);
            return;
        }
        stack.pop();
        show();
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() { goBack(); }

    /** Simple bascule : l'enfant comme l'adulte peut changer de mode. */
    private void leave() {
        if (printing.isBusy()) return;
        prefs.setKidsMode(false);
        finish();
    }

    private interface Check {
        /** Rend faux pour laisser la question ouverte. */
        boolean accept(String typed);
    }

    private void dialog(String question, final EditText field, int action, final Check check) {
        LinearLayout l = ui.column();
        l.setPadding(ui.dp(24), ui.dp(12), ui.dp(24), 0);
        l.addView(field, ui.full(0));
        final AlertDialog d = new AlertDialog.Builder(this).setTitle(question).setView(l)
                .setNegativeButton(R.string.cancel, null).setPositiveButton(action, null).create();
        d.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override public void onShow(DialogInterface x) {
                d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (check.accept(field.getText().toString().trim())) d.dismiss();
                    }
                });
            }
        });
        d.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        field.requestFocus();
        d.show();
    }

    // ---- Tuiles

    /** Carte blanche ; choisie, elle prend la couleur d'accent. */
    private Drawable back(boolean chosen) {
        GradientDrawable d = ui.round(chosen ? R.color.tint : R.color.panel, 24);
        if (chosen) d.setStroke(ui.dp(4), ui.color(R.color.primary));
        return d;
    }

    /** Dessin en couleur sur sa pastille, dans une carte. {@code tone} : une des six teintes. */
    private float scale() { return getResources().getConfiguration().smallestScreenWidthDp >= 600 ? 1.35f : 1; }

    private LinearLayout tile(String icon, String name, int tone, int iconDp, View.OnClickListener onClick) {
        LinearLayout t = ui.column();
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        t.setPadding(ui.dp(9), ui.dp(9), ui.dp(9), ui.dp(11));
        t.setBackground(back(false));
        t.setForeground(ripple(24));
        ui.shadow(t, 1.5f);
        t.setAccessibilityDelegate(new Ui.ButtonRole());
        t.setOnClickListener(onClick);
        t.addView(art(icon, tone, 17, 11), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(iconDp * scale() + 22)));
        TextView l = ui.label(name, scale() > 1 ? 17 : 15, R.color.on_panel);
        l.setTypeface(ui.bold());
        l.setGravity(Gravity.CENTER_HORIZONTAL);
        l.setMaxLines(3);
        l.setMinLines(scale() == 1 && name.indexOf(' ') > 0 && name.length() > 11 ? 2 : 1);
        t.addView(l, ui.full(8));
        return t;
    }

    private ImageView art(String icon, int tone, float radiusDp, float paddingDp) {
        ImageView i = new ImageView(this);
        i.setImageDrawable(new IconDrawable(KidsArt.iconFont(this), icon, ui.color(Ui.mark(tone))));
        i.setBackground(ui.round(Ui.swatch(tone), radiusDp));
        int p = ui.dp(paddingDp);
        i.setPadding(p, p, p, p);
        i.setScaleType(ImageView.ScaleType.FIT_XY);
        return i;
    }

    private Drawable ripple(float radiusDp) {
        return new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x22B84A24), null, ui.round(R.color.panel, radiusDp));
    }

    /** Range des tuiles en colonnes d'au moins {@code minDp}. */
    private View grid(List<? extends View> tiles, int minDp) {
        int columns = Math.max(minDp >= 150 && getResources().getConfiguration().fontScale > 1.15f ? 2 : 3,
                (int) ((getResources().getConfiguration().screenWidthDp - 32) / (minDp * scale())));
        LinearLayout l = ui.column();
        LinearLayout row = null;
        for (int i = 0; i < tiles.size(); i++) {
            if (i % columns == 0) {
                row = new LinearLayout(this);
                l.addView(row, ui.full(i == 0 ? 0 : 12));
            }
            fitWords(tiles.get(i), columns);
            row.addView(tiles.get(i), cell(i % columns));
        }
        for (int i = tiles.size(); i % columns != 0; i++) row.addView(new View(this), cell(i % columns));
        return l;
    }

    /** Réduit le nom d'une tuile pour qu'aucun mot ne soit coupé en deux. */
    private void fitWords(View tile, int columns) {
        if (((ViewGroup) tile).getChildCount() < 2) return;
        TextView t = (TextView) ((ViewGroup) tile).getChildAt(1);
        int room = (getResources().getDisplayMetrics().widthPixels - ui.dp(32 + 12 * (columns - 1))) / columns - ui.dp(20);
        float longest = 0;
        for (String word : t.getText().toString().split(" ")) longest = Math.max(longest, t.getPaint().measureText(word));
        if (longest > room) t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, t.getTextSize() * room / longest);
    }

    private LinearLayout.LayoutParams cell(int column) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
        if (column > 0) p.leftMargin = ui.dp(12);
        return p;
    }

    private View scrolling(View... views) {
        ScrollView s = new ScrollView(this);
        LinearLayout l = ui.column();
        l.setPadding(ui.dp(16), ui.dp(8), ui.dp(16), ui.dp(24));
        s.setVerticalScrollBarEnabled(false);
        for (int i = 0; i < views.length; i++) if (views[i] != null) l.addView(views[i], ui.full(i == 0 ? 0 : 14));
        s.addView(l);
        return s;
    }

    /** Tuile qui ouvre une page à imprimer. */
    private View item(String icon, final String name, int color, final Sheet sheet) {
        return tile(icon, name, color, 60, new View.OnClickListener() {
            @Override public void onClick(View v) { open(preview(name, sheet)); }
        });
    }

    // ---- Accueil et thèmes

    /** Premier onglet : tout ce qu'on invente. */
    private Screen create() {
        return new Screen(getString(R.string.kids_home)) {
            @Override View build() {
                boolean wide = getResources().getConfiguration().screenWidthDp >= 600;
                View words = feature(wide);
                View fresco = card(1, "🏰", "🐉", "🌟", R.string.kids_fresco, R.string.kids_fresco_hint, wide, new View.OnClickListener() {
                    @Override public void onClick(View v) { open(frescoWords()); }
                });
                heroBanner = card(3, "🧙", "📷", "🌟", R.string.kids_hero, R.string.kids_hero_hint, wide, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (!vignettes.isReady()) say(R.string.kids_hero_no_server);
                        else if (vignettes.isDrawing()) onVignetteError(R.string.kids_busy);
                        else characters.choose();
                    }
                });
                View camera = card(5, "📷", "❤", "⭐", R.string.kids_photo, R.string.kids_photo_hint, wide, new View.OnClickListener() {
                    @Override public void onClick(View v) { choosePhoto(); }
                });
                View workshop = card(2, Catalog.WORKSHOP, "🌸", "💎", R.string.kids_workshop, R.string.kids_workshop_hint, wide, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        startActivity(new Intent(KidsActivity.this, CreationActivity.class).putExtra(CreationActivity.FROM_KIDS, true));
                    }
                });
                View lucky = banner(4, "🎁", R.string.kids_surprise, R.string.kids_lucky_hint, wide, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        Catalog.Theme t = Catalog.THEMES[random.nextInt(Catalog.THEMES.length)];
                        open(drawing(t.drawings[random.nextInt(t.drawings.length)]));
                    }
                });
                onServerChanged();
                return scrolling(words, pair(fresco, camera), pair(heroBanner, workshop), lucky);
            }

            private View pair(View a, View b) {
                LinearLayout row = new LinearLayout(KidsActivity.this);
                row.addView(a, cell(0));
                row.addView(b, cell(1));
                return row;
            }

            /** Le bouton principal de l'application. */
            private View feature(boolean wide) {
                LinearLayout b = ui.row();
                b.setPadding(ui.dp(wide ? 28 : 20), ui.dp(wide ? 26 : 18), ui.dp(wide ? 28 : 16), ui.dp(wide ? 26 : 18));
                b.setBackground(ui.touchable(R.color.primary, 28));
                ui.shadow(b, 2);
                b.setAccessibilityDelegate(new Ui.ButtonRole());
                LinearLayout text = ui.column();
                TextView big = ui.title(getString(R.string.kids_words), wide ? 34 : 24);
                big.setTextColor(ui.color(R.color.on_primary));
                text.addView(big);
                text.addView(ui.label(getString(R.string.kids_words_hint), wide ? 19 : 15, R.color.on_primary), ui.full(6));
                b.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                b.addView(picture("🦄", "🚀", "🌟", R.color.on_primary), new LinearLayout.LayoutParams(ui.dp(wide ? 260 : 108), ui.dp(wide ? 170 : 100)));
                b.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { openWords(); }
                });
                return b;
            }

            private View card(int tone, String big, String left, String right, int name, int hint, boolean wide, View.OnClickListener onClick) {
                LinearLayout t = ui.column();
                t.setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(16));
                t.setBackground(back(false));
                t.setForeground(ripple(24));
                ui.shadow(t, 1.5f);
                t.setAccessibilityDelegate(new Ui.ButtonRole());
                t.setOnClickListener(onClick);
                View art = picture(big, left, right, Ui.mark(tone));
                art.setBackground(ui.round(Ui.swatch(tone), 18));
                t.addView(art, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(wide ? Math.max(150, Math.min(230, getResources().getConfiguration().screenHeightDp * 0.17f)) : 104)));
                TextView l = ui.title(getString(name), wide ? 21 : 17);
                l.setPadding(ui.dp(4), 0, ui.dp(4), 0);
                t.addView(l, ui.full(12));
                if (wide) {
                    TextView h = ui.label(getString(hint), 15, R.color.on_panel_soft);
                    h.setPadding(ui.dp(4), 0, ui.dp(4), 0);
                    t.addView(h, ui.full(4));
                }
                return t;
            }

            /** Une carte basse, sur toute la largeur. */
            private View banner(int tone, String icon, int name, int hint, boolean wide, View.OnClickListener onClick) {
                LinearLayout t = ui.row();
                t.setPadding(ui.dp(12), ui.dp(12), ui.dp(16), ui.dp(12));
                t.setBackground(back(false));
                t.setForeground(ripple(24));
                ui.shadow(t, 1.5f);
                t.setAccessibilityDelegate(new Ui.ButtonRole());
                t.setOnClickListener(onClick);
                int side = ui.dp(wide ? 76 : 56);
                t.addView(art(icon, tone, 18, wide ? 14 : 10), new LinearLayout.LayoutParams(side, side));
                LinearLayout text = ui.column();
                text.addView(ui.title(getString(name), wide ? 21 : 17));
                text.addView(ui.label(getString(hint), wide ? 15 : 14, R.color.on_panel_soft), ui.full(2));
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
                p.leftMargin = ui.dp(16);
                t.addView(text, p);
                return t;
            }

            /** Un grand dessin entre deux petits. */
            private View picture(final String big, final String left, final String right, int colorRes) {
                final android.graphics.Typeface font = KidsArt.iconFont(KidsActivity.this);
                final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                p.setColor(ui.color(colorRes));
                return new View(KidsActivity.this) {
                    @Override protected void onDraw(android.graphics.Canvas c) {
                        float w = getWidth(), h = getHeight(), side = Math.min(h * 0.72f, w * 0.5f), small = Math.min(h * 0.32f, w * 0.22f);
                        float x = (w - side) / 2, gap = Math.min(x - small - w * 0.02f, h * 0.16f);
                        c.drawPath(KidsArt.iconPath(font, big, box(x, (h - side) / 2, side)), p);
                        c.save();
                        c.rotate(-12, x - gap - small / 2, h * 0.28f);
                        c.drawPath(KidsArt.iconPath(font, left, box(x - gap - small, h * 0.12f, small)), p);
                        c.restore();
                        c.save();
                        c.rotate(12, x + side + gap + small / 2, h * 0.76f);
                        c.drawPath(KidsArt.iconPath(font, right, box(x + side + gap, h * 0.6f, small)), p);
                        c.restore();
                    }

                    private android.graphics.RectF box(float x, float y, float side) { return new android.graphics.RectF(x, y, x + side, y + side); }
                };
            }
        };
    }

    /** Deuxième onglet : des dessins prêts à imprimer. */
    private Screen themes() {
        return new Screen(getString(R.string.kids_tab_draw)) {
            @Override View build() {
                List<View> tiles = new ArrayList<>();
                for (Catalog.Theme t : Catalog.THEMES) add(tiles, t.icon, drawings(t));
                add(tiles, Catalog.MANDALA, mandalas());
                return scrolling(grid(tiles, 150));
            }
        };
    }

    /** Troisième onglet : à jouer, à découper, à offrir. */
    private Screen activities() {
        return new Screen(getString(R.string.kids_tab_play)) {
            @Override View build() {
                List<View> tiles = new ArrayList<>();
                add(tiles, Catalog.MAZE, mazes());
                add(tiles, Catalog.GAMES, games());
                add(tiles, Catalog.NAME, names());
                add(tiles, Catalog.DIPLOMA, diplomas());
                add(tiles, Catalog.BOOKMARK, bookmarks());
                return scrolling(grid(tiles, 180));
            }
        };
    }

    private void add(List<View> tiles, String icon, final Screen s) {
        tiles.add(tile(icon, s.title, pastel(tiles.size()), 72, new View.OnClickListener() {
            @Override public void onClick(View v) { open(s); }
        }));
    }

    private String name(String french) { return Names.of(this, french); }

    /** Teinte d'une tuile, pour que ses voisines soient différentes. */
    private static int pastel(int i) { return i % 6; }

    private Screen drawings(final Catalog.Theme theme) {
        return new Screen(name(theme.name)) {
            @Override View build() {
                List<View> tiles = new ArrayList<>();
                for (final Catalog.Drawing d : theme.drawings)
                    tiles.add(tile(d.icon, name(d.name), pastel(tiles.size()), 60, new View.OnClickListener() {
                        @Override public void onClick(View v) { open(drawing(d)); }
                    }));
                return scrolling(grid(tiles, 130));
            }
        };
    }

    private Screen mandalas() {
        return new Screen(getString(R.string.kids_mandalas)) {
            @Override View build() {
                List<View> tiles = new ArrayList<>();
                KidsArt art = new KidsArt(KidsActivity.this, 192);
                for (int i = 0; i < 12; i++) {
                    final Sheet sheet = new Sheet() {
                        @Override MonoImage draw(KidsArt a, long seed) { return a.mandala(seed); }
                    };
                    sheet.first = 100 + i;
                    LinearLayout t = tile(Catalog.MANDALA, getString(R.string.kids_mandala, i + 1), pastel(i), 104,
                            new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            open(preview(getString(R.string.kids_mandalas), sheet));
                        }
                    });
                    picture((ImageView) t.getChildAt(0), BlockRenderer.preview(art.mandala(sheet.first), INK));
                    tiles.add(t);
                }
                return scrolling(grid(tiles, 130));
            }
        };
    }

    /** Montre l'image elle-même, sur du papier blanc. */
    private void picture(ImageView into, Bitmap b) {
        into.setScaleType(ImageView.ScaleType.FIT_CENTER);
        into.setBackground(ui.round(R.color.paper, 17));
        into.setImageBitmap(b);
    }

    private Screen mazes() {
        return new Screen(getString(R.string.kids_mazes)) {
            @Override View build() {
                List<View> tiles = new ArrayList<>();
                int[] levels = {R.string.kids_easy, R.string.kids_medium, R.string.kids_hard};
                for (int l = 0; l < 3; l++) for (final String[] m : Catalog.MAZES) {
                    final int level = l + prefs.kidAge();
                    String name = getString(levels[l]);
                    tiles.add(item(m[0], name, pastel(l), new Sheet() {
                        @Override MonoImage draw(KidsArt a, long seed) { return a.maze(m[0], m[1], m[2], level, seed); }
                    }));
                }
                return scrolling(grid(tiles, 130));
            }
        };
    }

    private Screen games() {
        return new Screen(getString(R.string.kids_games)) {
            @Override View build() {
                List<View> tiles = new ArrayList<>();
                KidsArt art = new KidsArt(KidsActivity.this, 192);
                Sheet morpion = new Sheet() {
                    @Override MonoImage draw(KidsArt a, long seed) { return a.ticTacToe(); }
                };
                morpion.varies = false;
                tiles.add(item("⚔", getString(R.string.kids_tictactoe), pastel(0), morpion));
                Sheet dots = new Sheet() {
                    @Override MonoImage draw(KidsArt a, long seed) { return a.dots(); }
                };
                dots.varies = false;
                tiles.add(item(Catalog.GAMES, getString(R.string.kids_dots), pastel(1), dots));
                final int age = prefs.kidAge();
                if (age > 0) for (final Catalog.Theme t : Catalog.THEMES) { // il faut savoir lire
                    if (!art.hasWordSearch(t)) continue;
                    tiles.add(item(Catalog.SEARCH, getString(R.string.kids_search, name(t.name)), pastel(2), new Sheet() {
                        @Override MonoImage draw(KidsArt a, long seed) { return a.wordSearch(t, seed, age == 2); }
                    }));
                }
                for (final Catalog.Theme t : Catalog.THEMES)
                    tiles.add(item(t.icon, getString(R.string.kids_memory, name(t.name)), pastel(3), new Sheet() {
                        @Override MonoImage draw(KidsArt a, long seed) { return a.memory(t, seed, age == 0 ? 2 : age == 1 ? 3 : 4, age == 0 ? 3 : age == 1 ? 4 : 5); }
                    }));
                return scrolling(grid(tiles, 150));
            }
        };
    }

    /** Prénom et tranche d'âge de l'enfant : un seul endroit pour les voir et les changer. */
    private void paintProfile() {
        String name = prefs.kidName();
        String age = getString(AGES[prefs.kidAge()]);
        profile.setContentDescription(getString(R.string.kids_profile) + " : " + (name.isEmpty() ? "" : name + ", ") + age);
        TextView letter = (TextView) profile.getChildAt(0);
        letter.setText(name.isEmpty() ? "☺" : name.substring(0, name.offsetByCodePoints(0, 1)).toUpperCase(java.util.Locale.ROOT));
        TextView text = (TextView) profile.getChildAt(1);
        text.setText(name.isEmpty() ? age : name + " · " + age);
        text.setVisibility(getResources().getConfiguration().screenWidthDp >= 600 ? View.VISIBLE : View.GONE);
    }

    private void editProfile() {
        if (printing.isBusy()) return;
        final int[] age = {prefs.kidAge()};
        final EditText field = nameField();
        LinearLayout l = ui.column();
        l.setPadding(ui.dp(24), ui.dp(12), ui.dp(24), 0);
        l.addView(heading(R.string.kids_name));
        l.addView(field, ui.full(6));
        l.addView(heading(R.string.kids_age), ui.full(18));
        l.addView(ui.choices(AGES, age[0], new Ui.OnValue() {
            @Override public void set(int v) { age[0] = v; }
        }), ui.full(6));
        l.addView(ui.label(getString(R.string.kids_age_hint), 14, R.color.on_panel_soft), ui.full(12));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(l);
        new AlertDialog.Builder(this).setTitle(R.string.kids_profile).setView(scroll).setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.kids_ok, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) {
                        prefs.setKidName(field.getText().toString().trim());
                        prefs.setKidAge(age[0]);
                        show();
                    }
                }).show();
    }

    private TextView heading(int text) {
        TextView t = ui.label(getString(text), 16, R.color.on_panel);
        t.setTypeface(ui.bold());
        return t;
    }

    private EditText nameField() {
        EditText field = ui.field(R.string.kids_name_none, prefs.kidName(), false);
        field.setHint("");
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS
                | InputType.TYPE_TEXT_VARIATION_PERSON_NAME);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(16)});
        return field;
    }

    private View nameButton() {
        String name = prefs.kidName();
        TextView b = ui.button(R.string.kids_name_none, false);
        if (!name.isEmpty()) b.setText(getString(R.string.kids_name_button, name));
        b.setBackground(ui.touchable(R.color.panel, 18));
        ui.shadow(b, 1.5f);
        b.setMinHeight(ui.dp(56));
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { askName(null); }
        });
        return b;
    }

    private void askName(final Runnable next) {
        final EditText field = nameField();
        dialog(getString(R.string.kids_name_question), field, R.string.kids_ok, new Check() {
            @Override public boolean accept(String typed) {
                prefs.setKidName(typed);
                show();
                if (next != null && !typed.isEmpty()) next.run();
                return true;
            }
        });
    }

    /** Dessins proposés à côté du prénom : un par thème. */
    private static String friend(long seed) {
        Catalog.Theme t = Catalog.THEMES[(int) (seed % Catalog.THEMES.length)];
        return t.drawings[(int) (seed / Catalog.THEMES.length % t.drawings.length)].icon;
    }

    private Screen names() {
        return new Screen(getString(R.string.kids_name_theme)) {
            @Override View build() {
                List<View> tiles = new ArrayList<>();
                add(tiles, Catalog.NAME, R.string.kids_tag, 0);
                add(tiles, Catalog.DOOR, R.string.kids_door, 1);
                add(tiles, Catalog.NOTEBOOK, R.string.kids_labels, 2);
                return scrolling(nameButton(), grid(tiles, 150));
            }

            private void add(List<View> tiles, String icon, int label, final int kind) {
                final String name = getString(label);
                final Runnable go = new Runnable() {
                    @Override public void run() {
                        open(preview(name, new Sheet() {
                            @Override MonoImage draw(KidsArt a, long seed) {
                                String who = prefs.kidName();
                                return kind == 0 ? a.nameTag(who, friend(seed)) : kind == 1 ? a.door(who, friend(seed))
                                        : a.labels(who, friend(seed));
                            }
                        }));
                    }
                };
                tiles.add(tile(icon, name, pastel(kind), 60, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (prefs.kidName().isEmpty()) askName(go);
                        else go.run();
                    }
                }));
            }
        };
    }

    private Screen diplomas() {
        return new Screen(getString(R.string.kids_diplomas)) {
            @Override View build() {
                List<View> tiles = new ArrayList<>();
                tiles.add(item(Catalog.STAR, getString(R.string.kids_rewards), pastel(0), new Sheet() {
                    @Override MonoImage draw(KidsArt a, long seed) { return a.rewards(seed); }
                }));
                for (final Catalog.Drawing d : Catalog.DIPLOMAS) {
                    Sheet s = new Sheet() {
                        @Override MonoImage draw(KidsArt a, long seed) { return a.diploma(d.icon, d.name, prefs.kidName()); }
                    };
                    s.varies = false;
                    tiles.add(item(d.icon, name(d.name), pastel(tiles.size()), s));
                }
                return scrolling(nameButton(), grid(tiles, 150));
            }
        };
    }

    private Screen bookmarks() {
        return new Screen(getString(R.string.kids_bookmarks)) {
            @Override View build() {
                List<View> tiles = new ArrayList<>();
                for (final Catalog.Theme t : Catalog.THEMES)
                    tiles.add(item(t.icon, name(t.name), pastel(tiles.size()), new Sheet() {
                        @Override MonoImage draw(KidsArt a, long seed) { return a.bookmark(t, prefs.kidName(), seed); }
                    }));
                return scrolling(nameButton(), grid(tiles, 150));
            }
        };
    }

    private Screen gallery() {
        return new Screen(getString(R.string.kids_gallery)) {
            @Override View build() {
                List<View> tiles = new ArrayList<>();
                if (gallery.count() == 0) return emptyGallery();
                for (final String file : gallery.files()) {
                    LinearLayout t = tile(Catalog.GALLERY, "", 0, 116, new View.OnClickListener() {
                        @Override public void onClick(View v) { open(saved(file)); }
                    });
                    t.removeViewAt(1);
                    t.setPadding(ui.dp(9), ui.dp(9), ui.dp(9), ui.dp(9));
                    thumbnail(file, (ImageView) t.getChildAt(0));
                    t.setContentDescription(getString(R.string.kids_gallery) + " " + (tiles.size() + 1));
                    tiles.add(t);
                }
                return scrolling(grid(tiles, 170));
            }
        };
    }

    private View emptyGallery() {
        LinearLayout l = ui.column();
        l.setGravity(Gravity.CENTER);
        l.setPadding(ui.dp(32), 0, ui.dp(32), ui.dp(24));
        l.addView(art(Catalog.GALLERY, 0, 44, 32), new LinearLayout.LayoutParams(ui.dp(140), ui.dp(140)));
        TextView t = ui.label(getString(R.string.kids_gallery_empty), 18, R.color.on_panel_soft);
        t.setGravity(Gravity.CENTER);
        l.addView(t, ui.full(18));
        TextView go = ui.button(R.string.kids_words, true);
        go.setMinHeight(ui.dp(60));
        go.setTextSize(18);
        go.setPadding(ui.dp(28), 0, ui.dp(28), 0);
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openWords(); }
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = ui.dp(18);
        l.addView(go, p);
        return l;
    }

    private void thumbnail(final String file, final ImageView into) {
        into.setImageDrawable(null);
        renderThread.execute(new Runnable() {
            @Override public void run() {
                final Bitmap b = gallery.thumbnail(file);
                main.post(new Runnable() {
                    @Override public void run() { picture(into, b); }
                });
            }
        });
    }

    // ---- Photo

    /** Vraie photo, imprimée telle quelle : rien ne quitte l'appareil, aucun serveur. */
    private void choosePhoto() {
        if (printing.isBusy()) return;
        LinearLayout row = new LinearLayout(this);
        row.setPadding(ui.dp(20), ui.dp(16), ui.dp(20), ui.dp(12));
        final AlertDialog d = new AlertDialog.Builder(this).setTitle(R.string.kids_photo).setView(row)
                .setNegativeButton(R.string.cancel, null).create();
        View take = tile("📷", getString(R.string.hero_camera), 5, 64, new View.OnClickListener() {
            @Override public void onClick(View v) {
                d.dismiss();
                photos.camera();
            }
        });
        View pick = tile("🖼", getString(R.string.kids_photo_pick), 1, 64, new View.OnClickListener() {
            @Override public void onClick(View v) {
                d.dismiss();
                photos.gallery();
            }
        });
        row.addView(take, cell(0));
        row.addView(pick, cell(1));
        d.show();
    }

    private Screen photo(final Bitmap b) {
        final int[] frame = {photoFrame};
        final String day = java.text.DateFormat.getDateInstance(java.text.DateFormat.LONG,
                getResources().getConfiguration().getLocales().get(0)).format(new java.util.Date());
        Sheet s = new Sheet() {
            @Override MonoImage draw(KidsArt a, long seed) {
                photoFrame = frame[0];
                String name = prefs.kidName();
                return a.photo(b, frame[0], name.isEmpty() ? day : name + " · " + day);
            }
        };
        s.varies = false;
        s.formats = new int[]{R.string.kids_photo_plain, R.string.kids_photo_polaroid, R.string.kids_photo_stars};
        s.retake = new View.OnClickListener() {
            @Override public void onClick(View v) { choosePhoto(); }
        };
        return preview(getString(R.string.kids_photo), s, frame);
    }

    // ---- Page à imprimer

    private Screen saved(final String file) {
        final boolean wide = gallery.isWide(file);
        Sheet s = new Sheet() {
            @Override MonoImage draw(KidsArt a, long seed) {
                int width = prefs.printerModel().widthDots;
                return wide ? gallery.flat(file, width) : gallery.print(file, width);
            }
        };
        s.flat = wide;
        s.varies = false;
        s.file = file;
        return preview(getString(R.string.kids_gallery), s);
    }

    private void confirmDelete(final String file) {
        new AlertDialog.Builder(this).setMessage(R.string.kids_delete_ask).setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) {
                        gallery.delete(file);
                        goBack();
                    }
                }).show();
    }

    private Screen drawing(final Catalog.Drawing d) {
        final int[] format = {0};
        final Sheet s = new Sheet() {
            @Override MonoImage draw(KidsArt a, long seed) {
                return format[0] == 0 ? a.big(d.icon) : format[0] == 1 ? a.stickers(d.icon) : a.card(d.icon, d.name);
            }
        };
        s.varies = false;
        return preview(name(d.name), s, format);
    }

    private Screen preview(String name, Sheet sheet) { return preview(name, sheet, null); }

    private Screen preview(String name, final Sheet sheet, final int[] format) {
        return new Screen(name) {
            long seed = sheet.first >= 0 ? sheet.first : sheet.varies ? random.nextInt(100000) : 0;

            @Override View build() {
                LinearLayout l = ui.column();
                ScrollView scroll = new ScrollView(KidsActivity.this);
                LinearLayout desk = ui.column();
                desk.setGravity(Gravity.CENTER_HORIZONTAL);
                desk.setPadding(ui.dp(20), ui.dp(18), ui.dp(20), ui.dp(18));
                final ImageView paper = new ImageView(KidsActivity.this);
                paper.setBackground(ui.round(R.color.paper, 8));
                ui.shadow(paper, 6);
                paper.setAdjustViewBounds(true);
                paper.setPadding(ui.dp(12), ui.dp(16), ui.dp(12), ui.dp(16));
                paper.setContentDescription(title);
                if (sheet.flat) {
                    android.widget.HorizontalScrollView side = new android.widget.HorizontalScrollView(KidsActivity.this);
                    side.setClipToPadding(false);
                    side.setPadding(ui.dp(12), 0, ui.dp(12), 0);
                    paper.setPadding(0, ui.dp(10), 0, ui.dp(10));
                    android.util.DisplayMetrics screen = getResources().getDisplayMetrics();
                    side.addView(paper, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                            Math.max(ui.dp(150), Math.min(ui.dp(420), screen.heightPixels - ui.dp(330)))));
                    desk.setPadding(0, ui.dp(18), 0, ui.dp(18));
                    desk.addView(side);
                    LinearLayout.LayoutParams under = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    under.topMargin = ui.dp(12);
                    if (sheet.file == null) desk.addView(nameButton(), under);
                } else {
                    int width = Math.min(ui.dp(420 * scale()), getResources().getDisplayMetrics().widthPixels - ui.dp(40));
                    desk.addView(paper, new LinearLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT));
                }
                scroll.addView(desk);
                l.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

                LinearLayout bottom = ui.column();
                ui.sheet(bottom);
                bottom.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(16));
                if (format != null)
                    bottom.addView(ui.choices(sheet.formats, format[0], new Ui.OnValue() {
                        @Override public void set(int v) {
                            format[0] = v;
                            draw(sheet, seed, paper);
                        }
                    }));
                LinearLayout row = ui.row();
                if (sheet.varies) {
                    TextView other = ui.button(R.string.kids_another, false);
                    other.setMinHeight(ui.dp(64));
                    other.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            seed = random.nextInt(100000);
                            draw(sheet, seed, paper);
                        }
                    });
                    row.addView(other);
                }
                if (sheet.retake != null) {
                    View other = ui.icon(R.drawable.ic_camera, R.string.kids_photo_other, R.color.accent);
                    other.setOnClickListener(sheet.retake);
                    row.addView(other);
                }
                if (sheet.file != null) {
                    View delete = ui.icon(R.drawable.ic_delete, R.string.delete, R.color.danger);
                    delete.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) { if (!printing.isBusy()) confirmDelete(sheet.file); }
                    });
                    row.addView(delete);
                }
                TextView print = ui.button(R.string.kids_print, true);
                print.setTextSize(21);
                print.setMinHeight(ui.dp(64));
                print.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { print(sheet, seed); }
                });
                row.addView(print, main(row));
                bottom.addView(row, ui.full(format == null ? 0 : 10));
                l.addView(bottom);
                draw(sheet, seed, paper);
                return l;
            }
        };
    }

    /** Place du bouton principal, écarté de ceux qui le précèdent. */
    private LinearLayout.LayoutParams main(LinearLayout row) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        if (row.getChildCount() > 0) p.leftMargin = ui.dp(10);
        return p;
    }

    private void draw(final Sheet sheet, final long seed, final ImageView paper) {
        final int version = ++pageVersion, width = prefs.printerModel().widthDots;
        page = null;
        renderThread.execute(new Runnable() {
            @Override public void run() {
                final MonoImage ink = sheet.draw(new KidsArt(KidsActivity.this, width), seed);
                Bitmap full = ink == null ? null : BlockRenderer.preview(ink, INK);
                // Une longue frise dépasserait la taille d'image que certaines tablettes savent afficher.
                final Bitmap b = full != null && sheet.flat
                        ? Bitmap.createScaledBitmap(full, full.getWidth() / 2, full.getHeight() / 2, true) : full;
                main.post(new Runnable() {
                    @Override public void run() {
                        if (version != pageVersion) return;
                        page = ink;
                        paper.setImageBitmap(b);
                    }
                });
            }
        });
    }

    private void print(final Sheet sheet, final long seed) {
        if (page == null) return;
        printing.print(new PrintFlow.Source() {
            @Override public MonoImage image() {
                int width = prefs.printerModel().widthDots;
                // L'imprimante vient peut-être d'être choisie, avec une autre largeur de papier.
                MonoImage ink = page != null && (sheet.flat ? page.height : page.width) == width ? page
                        : sheet.draw(new KidsArt(KidsActivity.this, width), seed);
                return sheet.flat ? Fresco.turned(ink) : ink;
            }
        }, 1);
    }

    // ---- Fresque

    /** Un ou deux mots, puis la longueur. */
    private Screen frescoWords() {
        return new Screen(getString(R.string.kids_fresco)) {
            private final List<Fresco.World> picked = new ArrayList<>();
            private final List<View> tiles = new ArrayList<>();
            private TextView go, ask;

            @Override View build() {
                tiles.clear();
                LinearLayout l = ui.column();
                for (final Fresco.World w : Fresco.WORLDS) {
                    View t = tile(w.icon, name(w.name), pastel(tiles.size()), 60, new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            if (!picked.remove(w)) {
                                if (picked.size() == 2) picked.remove(0);
                                picked.add(w);
                            }
                            refresh();
                        }
                    });
                    t.setTag(w);
                    tiles.add(t);
                }
                l.addView(scrolling(ui.label(getString(R.string.kids_fresco_choose), 19, R.color.on_panel), grid(tiles, 130)),
                        new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
                LinearLayout bottom = ui.column();
                ui.sheet(bottom);
                bottom.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(16));
                bottom.addView(ui.choices(new int[]{R.string.kids_length_short, R.string.kids_length_medium,
                        R.string.kids_length_long}, frescoLength, new Ui.OnValue() {
                    @Override public void set(int v) { frescoLength = v; }
                }));
                LinearLayout row = ui.row();
                TextView surprise = ui.button(R.string.kids_surprise, false);
                surprise.setMinHeight(ui.dp(64));
                surprise.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        List<Fresco.World> all = new ArrayList<>(java.util.Arrays.asList(Fresco.WORLDS));
                        java.util.Collections.shuffle(all, random);
                        picked.clear();
                        picked.addAll(all.subList(0, 2));
                        refresh();
                    }
                });
                row.addView(surprise);
                go = ui.button(R.string.kids_fresco_go, true);
                go.setTextSize(20);
                go.setMinHeight(ui.dp(64));
                go.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (!picked.isEmpty()) open(fresco(new ArrayList<>(picked), new int[]{4, 7, 11}[frescoLength]));
                    }
                });
                row.addView(go, main(row));
                bottom.addView(row, ui.full(10));
                l.addView(bottom);
                ask = ui.button(R.string.kids_fresco_ask, false);
                ask.setMinHeight(ui.dp(56));
                ask.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (!vignettes.isReady()) say(R.string.kids_hero_no_server);
                        else if (vignettes.isDrawing()) onVignetteError(R.string.kids_busy);
                        else if (!picked.isEmpty()) vignettes.create(Fresco.request(picked), DrawingClient.KIDS_FRESCO, 3 + 3 * prefs.kidAge());
                    }
                });
                bottom.addView(ask, ui.full(8));
                refresh();
                return l;
            }

            @Override void refresh() {
                for (int i = 0; i < tiles.size(); i++) {
                    boolean on = picked.contains(tiles.get(i).getTag());
                    tiles.get(i).setSelected(on);
                    tiles.get(i).setBackground(back(on));
                }
                ask.setAlpha(picked.isEmpty() || !vignettes.isReady() ? 0.4f : 1f);
                go.setEnabled(!picked.isEmpty());
                go.setAlpha(picked.isEmpty() ? 0.4f : 1f);
            }
        };
    }

    /** La frise couchée, à faire défiler du doigt avant de l'imprimer. */
    private Screen fresco(final List<Fresco.World> worlds, final int slots) {
        final Sheet sheet = new Sheet() {
            @Override MonoImage draw(KidsArt a, long seed) {
                return Fresco.draw(KidsActivity.this, worlds, slots, prefs.kidAge(), prefs.kidName(), seed, prefs.printerModel().widthDots);
            }
        };
        sheet.flat = true;
        return preview(getString(R.string.kids_fresco), sheet);
    }

    // ---- Mots à combiner

    private void openWords() {
        step = 0;
        open(words());
    }

    private Screen words() {
        return new Screen(getString(R.string.kids_words)) {
            private TextView phrase, draw;
            private final int[] STEPS = {R.string.kids_who, R.string.kids_how, R.string.kids_where, R.string.kids_with};
            private LinearLayout chosen, steps;
            private final List<View> tiles = new ArrayList<>();

            @Override View build() {
                draw = null;
                LinearLayout l = ui.column();
                LinearLayout top = ui.column();
                top.setPadding(ui.dp(16), 0, ui.dp(16), ui.dp(10));
                chosen = ui.row();
                chosen.setMinimumHeight(ui.dp(52));
                top.addView(chosen);
                phrase = ui.label("", 18, R.color.on_panel);
                phrase.setTypeface(ui.bold());
                phrase.setMinLines(2);
                top.addView(phrase, ui.full(6));
                l.addView(top);

                final android.widget.FrameLayout list = new android.widget.FrameLayout(KidsActivity.this);
                steps = ui.row();
                for (int i = 0; i < STEPS.length; i++) {
                    final int index = i;
                    TextView t = ui.label(getString(STEPS[i]).replaceAll(" *\\(.*", ""), 16, R.color.on_panel);
                    t.setGravity(Gravity.CENTER);
                    t.setMaxLines(1);
                    t.setPadding(ui.dp(4), 0, ui.dp(4), 0);
                    t.setAutoSizeTextTypeUniformWithConfiguration(9, 16, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
                    t.setAccessibilityDelegate(new Ui.ButtonRole());
                    t.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            step = index;
                            showStep(list);
                        }
                    });
                    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ui.dp(48),
                            2 + t.getText().length()); // une question courte laisse sa place aux autres
                    if (i > 0) p.leftMargin = ui.dp(6);
                    steps.addView(t, p);
                }
                top.addView(steps, ui.full(8));
                l.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
                showStep(list);

                LinearLayout bottom = ui.column();
                ui.sheet(bottom);
                bottom.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(16));
                bottom.addView(ui.choices(new int[]{R.string.kids_style_line, R.string.kids_style_cute}, drawStyle,
                        new Ui.OnValue() {
                    @Override public void set(int v) { drawStyle = v; }
                }));
                LinearLayout row = ui.row();
                TextView surprise = ui.button(R.string.kids_surprise, false);
                surprise.setMinHeight(ui.dp(64));
                surprise.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        surprise();
                        refresh();
                    }
                });
                row.addView(surprise);
                draw = ui.button(R.string.kids_draw, true);
                draw.setTextSize(20);
                draw.setMinHeight(ui.dp(64));
                draw.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { drawWords(); }
                });
                row.addView(draw, main(row));
                bottom.addView(row, ui.full(10));
                l.addView(bottom);
                refresh();
                return l;
            }

            /** Une seule question à l'écran : qui, comment, où, ou avec quoi. */
            private void showStep(ViewGroup list) {
                tiles.clear();
                list.removeAllViews();
                list.addView(scrolling(group(new Catalog.Word[][]{Catalog.WHO, Catalog.HOW, Catalog.WHERE, Catalog.WITH}[step], step)));
                if (chosen != null && draw != null) refresh();
            }

            private View group(Catalog.Word[] words, final int kind) {
                List<View> mine = new ArrayList<>();
                for (final Catalog.Word w : words) {
                    View t = tile(w.icon, name(w.french), pastel(mine.size()), 52, new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            choose(w, kind);
                            refresh();
                        }
                    });
                    t.setTag(w);
                    mine.add(t);
                }
                tiles.addAll(mine);
                return grid(mine, 116);
            }

            @Override void refresh() {
                List<Catalog.Word> all = chosenWords();
                for (View t : tiles) {
                    boolean on = all.contains(t.getTag());
                    t.setSelected(on);
                    t.setBackground(KidsActivity.this.back(on));
                }
                boolean[] done = {!who.isEmpty(), how != null, where != null, !with.isEmpty()};
                for (int i = 0; i < done.length; i++) {
                    TextView t = (TextView) steps.getChildAt(i);
                    boolean here = i == step;
                    t.setSelected(here);
                    t.setBackground(ui.round(here ? R.color.on_panel : done[i] ? R.color.tint : R.color.panel, 16));
                    t.setTextColor(ui.color(here ? R.color.desk : done[i] ? R.color.accent : R.color.on_panel));
                    t.setTypeface(ui.bold());
                }
                chosen.removeAllViews();
                for (Catalog.Word w : all) {
                    ImageView i = art(w.icon, KidsActivity.pastel(kindOf(w)), 15, 8);
                    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ui.dp(50), ui.dp(50));
                    p.rightMargin = ui.dp(6);
                    chosen.addView(i, p);
                }
                phrase.setText(who.isEmpty() ? getString(R.string.kids_choose_who) : sentence());
                draw.setEnabled(!who.isEmpty());
                draw.setAlpha(who.isEmpty() ? 0.4f : 1f);
            }
        };
    }

    private static int kindOf(Catalog.Word w) {
        Catalog.Word[][] kinds = {Catalog.WHO, Catalog.HOW, Catalog.WHERE, Catalog.WITH};
        for (int i = 0; i < 4; i++) for (Catalog.Word x : kinds[i]) if (x == w) return i;
        return 0;
    }

    private List<Catalog.Word> chosenWords() {
        List<Catalog.Word> all = new ArrayList<>(who);
        if (how != null) all.add(how);
        if (where != null) all.add(where);
        all.addAll(with);
        return all;
    }

    private void choose(Catalog.Word w, int kind) {
        if (kind == 1) how = how == w ? null : w;
        else if (kind == 2) where = where == w ? null : w;
        else {
            List<Catalog.Word> l = kind == 0 ? who : with;
            if (l.remove(w)) return;
            if (l.size() == 2) l.remove(0);
            l.add(w);
        }
    }

    private void surprise() {
        who.clear();
        with.clear();
        who.add(pick(Catalog.WHO));
        if (random.nextInt(3) == 0) {
            Catalog.Word second = pick(Catalog.WHO);
            if (second != who.get(0)) who.add(second);
        }
        how = pick(Catalog.HOW);
        where = pick(Catalog.WHERE);
        with.add(pick(Catalog.WITH));
    }

    private Catalog.Word pick(Catalog.Word[] from) { return from[random.nextInt(from.length)]; }

    private String sentence() { return Catalog.sentence(this, who, how, where, with); }

    private void drawWords() {
        if (who.isEmpty()) return;
        if (!vignettes.isReady()) {
            openCollage();
            say(R.string.kids_no_server);
        } else if (vignettes.isDrawing()) {
            onVignetteError(R.string.kids_busy);
        } else {
            vignettes.create(Catalog.request(who, how, where, with),
                    drawStyle == 0 ? DrawingClient.KIDS_COLORING : DrawingClient.KIDS_CUTE, 3 + 3 * prefs.kidAge());
        }
    }

    private void openCollage() {
        final List<Catalog.Word> w = new ArrayList<>(who), o = new ArrayList<>(with);
        final Catalog.Word h = how, p = where;
        final String s = sentence();
        Sheet sheet = new Sheet() {
            @Override MonoImage draw(KidsArt a, long seed) { return a.collage(w, h, p, o, s); }
        };
        sheet.varies = false;
        open(preview(getString(R.string.kids_words), sheet));
    }

    @Override public void onVignetteProgress(String text, int minutes) {
        if (text == null) {
            waitBar.setVisibility(View.GONE);
            return;
        }
        showBar(minutes < 0 ? getString(R.string.kids_sending) : minutes == 0 ? getString(R.string.kids_soon)
                : getString(R.string.kids_minutes, minutes), null);
    }

    @Override public void onVignetteReady(final String file) {
        if (stack.size() == 1) show(); // « Mes dessins » apparaît avec le premier dessin
        showBar(getString(R.string.kids_ready), new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (printing.isBusy()) return;
                waitBar.setVisibility(View.GONE);
                open(saved(file));
            }
        });
    }

    @Override public void onServerChanged() {
        if (heroBanner != null) heroBanner.setAlpha(vignettes.isReady() ? 1 : 0.4f);
        if (!stack.isEmpty()) stack.peek().refresh();
    }

    @Override public void onVignetteError(int messageRes) {
        say(messageRes == R.string.kids_busy ? messageRes : R.string.kids_failed);
        if (vignettes.isDrawing()) vignettes.resume(); // la demande en cours reprend l'affichage
    }

    // ---- Barre de message

    private final Runnable hide = new Runnable() {
        @Override public void run() {
            messageShown = false;
            waitBar.setVisibility(View.GONE);
        }
    };

    /** Message durable ; {@code see} ajoute le bouton « Voir » à la place de la roue. */
    private void showBar(String text, View.OnClickListener see) {
        main.removeCallbacks(hide);
        messageShown = false;
        waitLabel.setText(text);
        waitWheel.setVisibility(see == null ? View.VISIBLE : View.GONE);
        waitAction.setVisibility(see == null ? View.GONE : View.VISIBLE);
        waitAction.setText(R.string.kids_see);
        waitAction.setOnClickListener(see);
        waitBar.setVisibility(View.VISIBLE);
    }

    private void say(int messageRes) {
        showBar(getString(messageRes), null);
        waitWheel.setVisibility(View.GONE);
        messageShown = true;
        main.postDelayed(hide, 8000);
    }

    // ---- Impression

    @Override public void onBusy(boolean on) {
        body.setAlpha(on ? 0.5f : 1f);
        if (!on) waitBar.setVisibility(View.GONE);
    }

    @Override public void onStep(int messageRes, int percent) {
        showBar(getString(messageRes) + (percent > 0 ? " " + percent + " %" : ""), null);
        waitAction.setText(R.string.cancel);
        waitAction.setVisibility(View.VISIBLE);
        waitAction.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { printing.cancel(); }
        });
    }

    @Override public void onMessage(int messageRes) {
        say(messageRes);
        if (vignettes.isDrawing()) vignettes.resume();
    }

    @Override public void onPrinterChanged() {}

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        printing.onResult(request, result);
        characters.onResult(request, result, data);
        photos.onResult(request, result, data);
    }

    @Override public void onRequestPermissionsResult(int request, String[] names, int[] results) {
        super.onRequestPermissionsResult(request, names, results);
        printing.onPermissions(request, results);
    }
}
