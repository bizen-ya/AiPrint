package org.bizen.aiprint.ui;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Typeface;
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
    private static final int[] PASTELS = {0xFFFFD9A8, 0xFFBFE8C4, 0xFFB9DCF7, 0xFFF9C9DD, 0xFFFFEB9C, 0xFFD6CCF5, 0xFFB5E9E3};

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

    private ViewGroup body;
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
    private int drawStyle, frescoLength = 1;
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
        prefs.setKidsMode(true);
        setContentView(frame());
        open(home());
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
        bar.setBackgroundColor(ui.color(R.color.panel));
        bar.setPadding(ui.dp(8), ui.dp(6), ui.dp(8), ui.dp(6));
        back = ui.icon(R.drawable.ic_back, R.string.kids_back, R.color.accent);
        back.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(56), ui.dp(56)));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { goBack(); }
        });
        bar.addView(back);
        title = ui.label("", 22, R.color.on_panel);
        title.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
        title.setMaxLines(2);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setPadding(ui.dp(10), 0, 0, 0);
        title.setAutoSizeTextTypeUniformWithConfiguration(14, 22, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        bar.addView(title, new LinearLayout.LayoutParams(0, ui.dp(56), 1));
        exit = ui.button(R.string.kids_exit, false);
        exit.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { leave(); }
        });
        bar.addView(exit);
        root.addView(bar);

        body = new android.widget.FrameLayout(this);
        root.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        waitBar = ui.row();
        waitBar.setBackgroundColor(ui.color(R.color.on_panel));
        waitBar.setPadding(ui.dp(16), ui.dp(4), ui.dp(8), ui.dp(4));
        waitBar.setMinimumHeight(ui.dp(56));
        waitWheel = new ProgressBar(this);
        waitBar.addView(waitWheel, new LinearLayout.LayoutParams(ui.dp(28), ui.dp(28)));
        waitLabel = ui.label("", 16, R.color.panel);
        waitLabel.setPadding(ui.dp(12), ui.dp(6), ui.dp(8), ui.dp(6));
        waitBar.addView(waitLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        waitAction = ui.button(R.string.kids_see, true);
        waitBar.addView(waitAction);
        waitBar.setVisibility(View.GONE);
        root.addView(waitBar);
        return root;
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
    }

    private void goBack() {
        if (printing.isBusy()) return;
        if (stack.size() < 2) {
            leave();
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

    private Drawable pastel(int color, boolean chosen) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(ui.dp(22));
        if (chosen) d.setStroke(ui.dp(5), ui.color(R.color.accent));
        return d;
    }

    private LinearLayout tile(String icon, String name, int color, int iconDp, View.OnClickListener onClick) {
        LinearLayout t = ui.column();
        t.setGravity(Gravity.CENTER);
        t.setPadding(ui.dp(6), ui.dp(12), ui.dp(6), ui.dp(10));
        t.setBackground(pastel(color, false));
        t.setAccessibilityDelegate(new Ui.ButtonRole());
        t.setOnClickListener(onClick);
        ImageView i = new ImageView(this);
        i.setImageDrawable(new IconDrawable(KidsArt.iconFont(this), icon, INK));
        i.setScaleType(ImageView.ScaleType.FIT_XY);
        t.addView(i, new LinearLayout.LayoutParams(ui.dp(iconDp), ui.dp(iconDp)));
        TextView l = ui.label(name, 15, R.color.ink);
        l.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        l.setGravity(Gravity.CENTER);
        l.setMaxLines(2);
        l.setMinLines(name.indexOf(' ') > 0 && name.length() > 11 ? 2 : 1);
        t.addView(l, ui.full(8));
        return t;
    }

    /** Range des tuiles en colonnes d'au moins {@code minDp}. */
    private View grid(List<? extends View> tiles, int minDp) {
        int columns = Math.max(3, (getResources().getConfiguration().screenWidthDp - 24) / minDp);
        LinearLayout l = ui.column();
        LinearLayout row = null;
        for (int i = 0; i < tiles.size(); i++) {
            if (i % columns == 0) {
                row = new LinearLayout(this);
                l.addView(row, ui.full(i == 0 ? 0 : 10));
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
        int room = (getResources().getDisplayMetrics().widthPixels - ui.dp(24 + 10 * (columns - 1))) / columns - ui.dp(14);
        float longest = 0;
        for (String word : t.getText().toString().split(" ")) longest = Math.max(longest, t.getPaint().measureText(word));
        if (longest > room) t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, t.getTextSize() * room / longest);
    }

    private LinearLayout.LayoutParams cell(int column) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
        if (column > 0) p.leftMargin = ui.dp(10);
        return p;
    }

    private View scrolling(View... views) {
        ScrollView s = new ScrollView(this);
        LinearLayout l = ui.column();
        l.setPadding(ui.dp(12), ui.dp(14), ui.dp(12), ui.dp(20));
        for (int i = 0; i < views.length; i++) if (views[i] != null) l.addView(views[i], ui.full(i == 0 ? 0 : 12));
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

    private Screen home() {
        return new Screen(getString(R.string.kids_home)) {
            @Override View build() {
                View words = banner(R.drawable.ic_sparkle, R.string.kids_words, R.string.kids_words_hint,
                        new View.OnClickListener() {
                    @Override public void onClick(View v) { open(words()); }
                });
                View hero = banner(R.drawable.ic_smile, R.string.kids_hero, R.string.kids_hero_hint, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (!vignettes.isReady()) say(R.string.kids_hero_no_server);
                        else if (vignettes.isDrawing()) onVignetteError(R.string.kids_busy);
                        else characters.choose();
                    }
                });

                List<View> tiles = new ArrayList<>();
                tiles.add(tile(Catalog.WORKSHOP, getString(R.string.kids_workshop), pastel(6), 60, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        startActivity(new Intent(KidsActivity.this, CreationActivity.class)
                                .putExtra(CreationActivity.FROM_KIDS, true));
                    }
                }));
                if (gallery.count() > 0) add(tiles, Catalog.GALLERY, gallery());
                for (Catalog.Theme t : Catalog.THEMES) add(tiles, t.icon, drawings(t));
                add(tiles, Catalog.MANDALA, mandalas());
                add(tiles, Catalog.MAZE, mazes());
                add(tiles, Catalog.GAMES, games());
                add(tiles, Catalog.NAME, names());
                add(tiles, Catalog.DIPLOMA, diplomas());
                add(tiles, Catalog.BOOKMARK, bookmarks());
                View fresco = banner(R.drawable.ic_image, R.string.kids_fresco, R.string.kids_fresco_hint, new View.OnClickListener() {
                    @Override public void onClick(View v) { open(frescoWords()); }
                });
                heroBanner = hero;
                onServerChanged();
                return scrolling(words, fresco, hero, grid(tiles, 150));
            }

            private View banner(int icon, int name, int hint, View.OnClickListener onClick) {
                LinearLayout b = ui.row();
                b.setPadding(ui.dp(18), ui.dp(14), ui.dp(18), ui.dp(14));
                b.setBackground(ui.touchable(R.color.accent, 24));
                b.setAccessibilityDelegate(new Ui.ButtonRole());
                ImageView i = new ImageView(KidsActivity.this);
                i.setImageResource(icon);
                i.setImageTintList(android.content.res.ColorStateList.valueOf(ui.color(R.color.on_accent)));
                b.addView(i, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
                LinearLayout text = ui.column();
                TextView big = ui.label(getString(name), 21, R.color.on_accent);
                big.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
                text.addView(big);
                text.addView(ui.label(getString(hint), 15, R.color.on_accent));
                text.setPadding(ui.dp(14), 0, 0, 0);
                b.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                b.setOnClickListener(onClick);
                return b;
            }

            private void add(List<View> tiles, String icon, final Screen s) {
                tiles.add(tile(icon, s.title, pastel(tiles.size()), 60, new View.OnClickListener() {
                    @Override public void onClick(View v) { open(s); }
                }));
            }
        };
    }

    private String name(String french) { return Names.of(this, french); }

    private static int pastel(int i) { return PASTELS[i % PASTELS.length]; }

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
                    LinearLayout t = tile(Catalog.MANDALA, getString(R.string.kids_mandala, i + 1), pastel(i), 84,
                            new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            open(preview(getString(R.string.kids_mandalas), sheet));
                        }
                    });
                    ((ImageView) t.getChildAt(0)).setImageBitmap(BlockRenderer.preview(art.mandala(sheet.first), INK));
                    tiles.add(t);
                }
                return scrolling(grid(tiles, 130));
            }
        };
    }

    private Screen mazes() {
        return new Screen(getString(R.string.kids_mazes)) {
            @Override View build() {
                List<View> tiles = new ArrayList<>();
                int[] levels = {R.string.kids_easy, R.string.kids_medium, R.string.kids_hard};
                for (int l = 0; l < 3; l++) for (final String[] m : Catalog.MAZES) {
                    final int level = l;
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
                for (final Catalog.Theme t : Catalog.THEMES) {
                    if (!art.hasWordSearch(t)) continue;
                    tiles.add(item(Catalog.SEARCH, getString(R.string.kids_search, name(t.name)), pastel(2), new Sheet() {
                        @Override MonoImage draw(KidsArt a, long seed) { return a.wordSearch(t, seed); }
                    }));
                }
                for (final Catalog.Theme t : Catalog.THEMES)
                    tiles.add(item(t.icon, getString(R.string.kids_memory, name(t.name)), pastel(3), new Sheet() {
                        @Override MonoImage draw(KidsArt a, long seed) { return a.memory(t, seed); }
                    }));
                return scrolling(grid(tiles, 150));
            }
        };
    }

    private View nameButton() {
        String name = prefs.kidName();
        TextView b = ui.button(R.string.kids_name_none, false);
        if (!name.isEmpty()) b.setText(getString(R.string.kids_name_button, name));
        b.setMinHeight(ui.dp(56));
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { askName(null); }
        });
        return b;
    }

    private void askName(final Runnable next) {
        final EditText field = ui.field(R.string.kids_name_none, prefs.kidName(), false);
        field.setHint("");
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS
                | InputType.TYPE_TEXT_VARIATION_PERSON_NAME);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(16)});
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
                for (final String file : gallery.files()) {
                    LinearLayout t = tile(Catalog.GALLERY, "", 0xFFFFFFFF, 96, new View.OnClickListener() {
                        @Override public void onClick(View v) { open(saved(file)); }
                    });
                    t.removeViewAt(1);
                    thumbnail(file, (ImageView) t.getChildAt(0));
                    t.setContentDescription(getString(R.string.kids_gallery) + " " + (tiles.size() + 1));
                    tiles.add(t);
                }
                return scrolling(grid(tiles, 130));
            }
        };
    }

    private void thumbnail(final String file, final ImageView into) {
        into.setImageDrawable(null);
        renderThread.execute(new Runnable() {
            @Override public void run() {
                final Bitmap b = gallery.thumbnail(file);
                main.post(new Runnable() {
                    @Override public void run() { into.setImageBitmap(b); }
                });
            }
        });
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
                paper.setBackgroundColor(ui.color(R.color.paper));
                paper.setElevation(ui.dp(3));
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
                    int width = Math.min(ui.dp(420), getResources().getDisplayMetrics().widthPixels - ui.dp(40));
                    desk.addView(paper, new LinearLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT));
                }
                scroll.addView(desk);
                l.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

                LinearLayout bottom = ui.column();
                bottom.setBackgroundColor(ui.color(R.color.panel));
                bottom.setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(12));
                if (format != null)
                    bottom.addView(ui.choices(new int[]{R.string.kids_format_big, R.string.kids_format_small,
                            R.string.kids_format_card}, format[0], new Ui.OnValue() {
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
                if (sheet.file != null) {
                    View delete = ui.icon(R.drawable.ic_delete, R.string.delete, R.color.danger);
                    delete.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) { if (!printing.isBusy()) confirmDelete(sheet.file); }
                    });
                    row.addView(delete);
                }
                TextView print = ui.button(R.string.kids_print, true);
                print.setTextSize(20);
                print.setMinHeight(ui.dp(64));
                print.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { print(sheet, seed); }
                });
                row.addView(print, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                bottom.addView(row, ui.full(format == null ? 0 : 10));
                l.addView(bottom);
                draw(sheet, seed, paper);
                return l;
            }
        };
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
                    View t = tile(w.icon, name(w.name), pastel(0), 60, new View.OnClickListener() {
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
                bottom.setBackgroundColor(ui.color(R.color.panel));
                bottom.setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(12));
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
                row.addView(go, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                bottom.addView(row, ui.full(10));
                l.addView(bottom);
                ask = ui.button(R.string.kids_fresco_ask, false);
                ask.setMinHeight(ui.dp(56));
                ask.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (!vignettes.isReady()) say(R.string.kids_hero_no_server);
                        else if (vignettes.isDrawing()) onVignetteError(R.string.kids_busy);
                        else if (!picked.isEmpty()) vignettes.create(Fresco.request(picked), DrawingClient.KIDS_FRESCO);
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
                    tiles.get(i).setBackground(pastel(KidsActivity.pastel(i), on));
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
                return Fresco.draw(KidsActivity.this, worlds, slots, prefs.kidName(), seed, prefs.printerModel().widthDots);
            }
        };
        sheet.flat = true;
        return preview(getString(R.string.kids_fresco), sheet);
    }

    // ---- Mots à combiner

    private Screen words() {
        return new Screen(getString(R.string.kids_words)) {
            private TextView phrase, draw;
            private LinearLayout chosen;
            private final List<View> tiles = new ArrayList<>();

            @Override View build() {
                tiles.clear();
                LinearLayout l = ui.column();
                LinearLayout top = ui.column();
                top.setBackgroundColor(ui.color(R.color.panel));
                top.setPadding(ui.dp(16), ui.dp(4), ui.dp(16), ui.dp(12));
                chosen = ui.row();
                chosen.setMinimumHeight(ui.dp(52));
                top.addView(chosen);
                phrase = ui.label("", 18, R.color.on_panel);
                phrase.setMinLines(2);
                top.addView(phrase, ui.full(6));
                l.addView(top);

                View list = scrolling(heading(R.string.kids_who), group(Catalog.WHO, 0), heading(R.string.kids_how),
                        group(Catalog.HOW, 1), heading(R.string.kids_where), group(Catalog.WHERE, 2),
                        heading(R.string.kids_with), group(Catalog.WITH, 3));
                l.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

                LinearLayout bottom = ui.column();
                bottom.setBackgroundColor(ui.color(R.color.panel));
                bottom.setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(12));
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
                row.addView(draw, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                bottom.addView(row, ui.full(10));
                l.addView(bottom);
                refresh();
                return l;
            }

            private View heading(int text) {
                TextView t = ui.label(getString(text), 19, R.color.on_panel);
                t.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
                return t;
            }

            private View group(Catalog.Word[] words, final int kind) {
                List<View> mine = new ArrayList<>();
                for (final Catalog.Word w : words) {
                    View t = tile(w.icon, name(w.french), pastel(kind), 48, new View.OnClickListener() {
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
                    int kind = kindOf((Catalog.Word) t.getTag());
                    t.setBackground(pastel(KidsActivity.pastel(kind), on));
                }
                chosen.removeAllViews();
                for (Catalog.Word w : all) {
                    ImageView i = new ImageView(KidsActivity.this);
                    i.setImageDrawable(new IconDrawable(KidsArt.iconFont(KidsActivity.this), w.icon, INK));
                    i.setBackground(pastel(KidsActivity.pastel(kindOf(w)), false));
                    i.setPadding(ui.dp(7), ui.dp(7), ui.dp(7), ui.dp(7));
                    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48));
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
                    drawStyle == 0 ? DrawingClient.KIDS_COLORING : DrawingClient.KIDS_CUTE);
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
    }

    @Override public void onRequestPermissionsResult(int request, String[] names, int[] results) {
        super.onRequestPermissionsResult(request, names, results);
        printing.onPermissions(request, results);
    }
}
