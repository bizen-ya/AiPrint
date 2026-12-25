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
        return t;
    }

    TextView button(int text, boolean primary) {
        TextView t = label(c.getString(text), 16, primary ? R.color.on_accent : R.color.accent);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(48));
        t.setPadding(dp(18), 0, dp(18), 0);
        t.setBackground(touchable(primary ? R.color.accent : R.color.panel, 12));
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
        e.setBackground(round(R.color.field, 12));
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
        l.setBackground(round(R.color.field, 12));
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
            t.setBackground(on ? round(R.color.accent, 12) : null);
            t.setTextColor(color(on ? R.color.on_accent : R.color.on_panel));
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
        t.setBackground(round(on ? R.color.accent : R.color.field, 12));
        t.setTextColor(color(on ? R.color.on_accent : R.color.on_panel));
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
