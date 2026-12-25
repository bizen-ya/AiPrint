package org.bizen.aiprint.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import org.bizen.aiprint.R;

/** Petits composants partagés par les écrans. */
final class Ui {
    interface OnValue {
        void set(int value);
    }

    final Context c;

    Ui(Context c) { this.c = c; }

    int dp(float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    int color(int res) { return c.getColor(res); }

    GradientDrawable round(int colorRes, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color(colorRes));
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    Drawable touchable(int colorRes, float radiusDp) {
        int ripple = (color(R.color.on_panel) & 0xFFFFFF) | 0x33000000;
        return new RippleDrawable(ColorStateList.valueOf(ripple), round(colorRes, radiusDp), round(colorRes, radiusDp));
    }

    /** Carte blanche très arrondie, à l'ombre à peine visible. */
    void card(View v, float radiusDp) {
        v.setBackground(touchable(R.color.panel, radiusDp));
        shadow(v, 1.5f);
    }

    void shadow(View v, float dp) {
        v.setElevation(dp(dp));
        v.setOutlineSpotShadowColor(0xFF5A3A20);
        v.setOutlineAmbientShadowColor(0xFF5A3A20);
    }

    /** Fond de ce qui est choisi, ou de ce qui peut l'être. */
    GradientDrawable option(boolean on, int offRes, float radiusDp) {
        GradientDrawable d = round(on ? R.color.tint : offRes, radiusDp);
        if (on) d.setStroke(dp(2), color(R.color.edge));
        return d;
    }

    private static final int[] SWATCHES = {R.color.swatch1, R.color.swatch2, R.color.swatch3, R.color.swatch4, R.color.swatch5, R.color.swatch6};
    private static final int[] MARKS = {R.color.mark1, R.color.mark2, R.color.mark3, R.color.mark4, R.color.mark5, R.color.mark6};

    /** Une teinte par sujet : le fond de la pastille, puis son icône. */
    static int swatch(int i) { return SWATCHES[i % SWATCHES.length]; }

    static int mark(int i) { return MARKS[i % MARKS.length]; }

    /** Pastille colorée avec une icône au trait. */
    android.widget.ImageView badge(int drawable, int tone, int sizeDp) {
        android.widget.ImageView i = new android.widget.ImageView(c);
        i.setImageResource(drawable);
        i.setImageTintList(ColorStateList.valueOf(color(mark(tone))));
        i.setBackground(round(swatch(tone), sizeDp * 0.31f));
        int p = dp(sizeDp * 0.25f);
        i.setPadding(p, p, p, p);
        i.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return i;
    }

    Typeface bold() { return c.getResources().getFont(R.font.figtree_bold); }

    Typeface black() { return c.getResources().getFont(R.font.figtree_black); }

    TextView title(CharSequence s, float sp) {
        TextView t = label(s, sp, R.color.on_panel);
        t.setTypeface(black());
        t.setLetterSpacing(-0.02f);
        return t;
    }

    /** Panneau du bas, arrondi en haut. */
    void sheet(View v) {
        GradientDrawable d = round(R.color.panel, 0);
        float r = dp(26);
        d.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        v.setBackground(d);
        shadow(v, 10);
    }

    /** Message flottant, au-dessus du panneau du bas. */
    LinearLayout.LayoutParams floating(View bar) {
        bar.setBackground(round(R.color.notice, 18));
        shadow(bar, 4);
        LinearLayout.LayoutParams p = full(0);
        p.setMargins(dp(12), dp(4), dp(12), dp(10));
        return p;
    }

    /** Haut d'un écran : retour et titre, sans barre. */
    LinearLayout header(int text, View.OnClickListener onBack) {
        LinearLayout bar = row();
        bar.setPadding(dp(12), dp(10), dp(12), dp(8));
        View back = icon(R.drawable.ic_back, R.string.kids_back, R.color.on_panel);
        shadow(back, 1.5f);
        back.setOnClickListener(onBack);
        bar.addView(back);
        TextView t = title(text == 0 ? "" : c.getString(text), 23);
        t.setPadding(dp(14), 0, dp(8), 0);
        t.setMaxLines(2);
        bar.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        return bar;
    }

    LinearLayout row() {
        LinearLayout l = new LinearLayout(c);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    LinearLayout column() {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    TextView label(CharSequence s, float sp, int colorRes) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color(colorRes));
        t.setTypeface(c.getResources().getFont(R.font.figtree_regular));
        return t;
    }

    TextView button(int text, boolean primary) {
        TextView t = label(c.getString(text), 16, primary ? R.color.on_primary : R.color.on_panel);
        t.setTypeface(bold());
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(48));
        t.setPadding(dp(18), 0, dp(18), 0);
        t.setBackground(touchable(primary ? R.color.primary : R.color.field, primary ? 16 : 14));
        t.setAccessibilityDelegate(new ButtonRole());
        return t;
    }

    ImageButton icon(int drawable, int description, int colorRes) {
        ImageButton b = new ImageButton(c);
        b.setImageResource(drawable);
        b.setImageTintList(ColorStateList.valueOf(color(colorRes)));
        b.setBackground(touchable(R.color.panel, 24));
        b.setContentDescription(c.getString(description));
        b.setTooltipText(c.getString(description));
        b.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        return b;
    }

    EditText field(int hint, String value, boolean multiline) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setText(value);
        e.setSelection(e.length());
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        e.setTextColor(color(R.color.on_panel));
        e.setHintTextColor(color(R.color.on_panel_soft));
        e.setBackground(round(R.color.field, 14));
        e.setTypeface(c.getResources().getFont(R.font.figtree_regular));
        e.setPadding(dp(14), dp(12), dp(14), dp(12));
        int type = android.text.InputType.TYPE_CLASS_TEXT;
        if (multiline) {
            type |= android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                    | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES;
            e.setMaxLines(5);
            e.setMinLines(2);
            e.setGravity(Gravity.TOP);
        }
        e.setInputType(type);
        return e;
    }

    /** Choix exclusif entre quelques options courtes. */
    View choices(int[] labels, int selected, final OnValue onValue) {
        final LinearLayout l = row();
        l.setBackground(round(R.color.field, 14));
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            TextView t = label(c.getString(labels[i]), 14, R.color.on_panel);
            t.setGravity(Gravity.CENTER);
            t.setMinHeight(dp(44));
            t.setPadding(dp(4), dp(4), dp(4), dp(4));
            t.setAccessibilityDelegate(new ButtonRole());
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    select(l, index);
                    onValue.set(index);
                }
            });
            l.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
        }
        select(l, selected);
        return l;
    }

    private void select(LinearLayout l, int index) {
        for (int i = 0; i < l.getChildCount(); i++) {
            TextView t = (TextView) l.getChildAt(i);
            boolean on = i == index;
            t.setSelected(on);
            t.setBackground(on ? option(true, 0, 14) : null);
            t.setTypeface(on ? bold() : c.getResources().getFont(R.font.figtree_regular));
            t.setTextColor(color(on ? R.color.accent : R.color.on_panel));
        }
    }

    /** Bouton marche/arrêt. */
    TextView toggle(int text, boolean on, final OnValue onValue) {
        final TextView t = label(c.getString(text), 14, R.color.on_panel);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(44));
        t.setPadding(dp(16), 0, dp(16), 0);
        t.setAccessibilityDelegate(new ButtonRole());
        paintToggle(t, on);
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                paintToggle(t, !t.isSelected());
                onValue.set(t.isSelected() ? 1 : 0);
            }
        });
        return t;
    }

    private void paintToggle(TextView t, boolean on) {
        t.setSelected(on);
        t.setBackground(option(on, R.color.field, 14));
        t.setTextColor(color(on ? R.color.accent : R.color.on_panel));
    }

    View slider(int text, final int min, int max, final int step, int value, final OnValue onValue) {
        LinearLayout l = row();
        TextView t = label(c.getString(text), 14, R.color.on_panel_soft);
        l.addView(t, new LinearLayout.LayoutParams(dp(88), ViewGroup.LayoutParams.WRAP_CONTENT));
        SeekBar s = new SeekBar(c);
        s.setMax((max - min) / step);
        s.setProgress((value - min) / step);
        s.setContentDescription(c.getString(text));
        s.setPadding(dp(14), dp(12), dp(14), dp(12));
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int p, boolean user) {
                if (user) onValue.set(min + p * step);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        l.addView(s, new LinearLayout.LayoutParams(0, dp(48), 1));
        return l;
    }

    LinearLayout.LayoutParams full(float topDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(topDp);
        return p;
    }

    /** Annonce une vue comme un bouton aux lecteurs d'écran. */
    static final class ButtonRole extends View.AccessibilityDelegate {
        @Override public void onInitializeAccessibilityNodeInfo(View v, android.view.accessibility.AccessibilityNodeInfo i) {
            super.onInitializeAccessibilityNodeInfo(v, i);
            i.setClassName("android.widget.Button");
        }
    }
}
