package org.bizen.aiprint.ui;

import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.bizen.aiprint.R;
import org.bizen.aiprint.doc.Block;
import org.bizen.aiprint.doc.SharedText;

/** Panneau de réglage d'un élément. Chaque changement se voit aussitôt sur le ticket derrière. */
final class BlockSheet {
    interface Host {
        void onBlockChanged(Block b);
        void onMove(Block b, int direction);
        void onDuplicate(Block b);
        void onDelete(Block b);
        /** Redemander une vignette avec la même description. */
        void onDrawAgain(Block b);
        /** Vrai si le serveur de dessins est disponible. */
        boolean canDraw();
        /** Changer un texte en liste à cocher. */
        void onToList(Block b);
        void onSheetShown(int height);
        void onSheetClosed(Block b);
    }

    private final Ui ui;
    private final Block b;
    private final Host host;
    private final Dialog dialog;
    private final LinearLayout body;
    private EditText input;

    BlockSheet(Context c, Block block, Host h) {
        ui = new Ui(c);
        b = block;
        host = h;
        dialog = new Dialog(c, R.style.Sheet);

        LinearLayout root = ui.column();
        root.setBackground(ui.round(R.color.panel, 20));
        root.setPadding(ui.dp(16), ui.dp(8), ui.dp(16), ui.dp(16));
        root.addView(header());
        body = ui.column();
        ScrollView scroll = new ScrollView(c);
        scroll.addView(body);
        root.addView(scroll);
        fill();
        dialog.setContentView(root);

        Window w = dialog.getWindow();
        w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        w.setGravity(Gravity.BOTTOM);
        w.setNavigationBarColor(ui.color(R.color.panel));
        dialog.setCanceledOnTouchOutside(true);
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface d) { host.onSheetClosed(b); }
        });
        root.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int l, int t, int r, int bottom, int ol, int ot, int or, int ob) {
                if (bottom - t != ob - ot) host.onSheetShown(bottom - t);
            }
        });
    }

    void show() {
        boolean typing = input != null && b.text.isEmpty();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | (typing ? WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
                : WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN));
        if (typing) input.requestFocus();
        dialog.show();
    }

    Block block() { return b; }

    void dismiss() { dialog.dismiss(); }

    private View header() {
        int[] titles = {R.string.edit_text, R.string.edit_list, R.string.edit_image, R.string.edit_code, R.string.edit_line};
        LinearLayout l = ui.row();
        TextView t = ui.label(ui.c.getString(titles[b.type.ordinal()]), 18, R.color.on_panel);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        l.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        add(l, R.drawable.ic_up, R.string.move_up, R.color.on_panel, new Runnable() {
            @Override public void run() { host.onMove(b, -1); }
        });
        add(l, R.drawable.ic_down, R.string.move_down, R.color.on_panel, new Runnable() {
            @Override public void run() { host.onMove(b, 1); }
        });
        add(l, R.drawable.ic_copy, R.string.duplicate, R.color.on_panel, new Runnable() {
            @Override public void run() {
                dismiss();
                host.onDuplicate(b);
            }
        });
        add(l, R.drawable.ic_delete, R.string.delete, R.color.danger, new Runnable() {
            @Override public void run() {
                dismiss();
                host.onDelete(b);
            }
        });
        return l;
    }

    private void add(LinearLayout l, int icon, int text, int color, final Runnable action) {
        View v = ui.icon(icon, text, color);
        v.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) { action.run(); }
        });
        l.addView(v);
    }

    private void changed() { host.onBlockChanged(b); }

    private void fill() {
        switch (b.type) {
            case TEXT:
                input(R.string.hint_text, true);
                fontAndSize();
                body.addView(ui.choices(new int[]{R.string.align_left, R.string.align_center, R.string.align_right},
                        b.align, new Ui.OnValue() {
                            @Override public void set(int v) { b.align = v; changed(); }
                        }), ui.full(10));
                toggles(true);
                TextView list = ui.button(R.string.to_list, false);
                list.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (b.text.trim().isEmpty()) return;
                        dismiss();
                        host.onToList(b);
                    }
                });
                body.addView(list, ui.full(6));
                break;
            case LIST:
                input(R.string.hint_list, true);
                fontAndSize();
                toggles(false);
                if (b.text.contains(SharedText.CHECKED))
                    body.addView(ui.toggle(R.string.hide_checked, b.style == Block.HIDE_CHECKED, new Ui.OnValue() {
                        @Override public void set(int v) { b.style = v == 1 ? Block.HIDE_CHECKED : 0; changed(); }
                    }), ui.full(10));
                break;
            case IMAGE: image(); break;
            case CODE: code(); break;
            default:
                body.addView(ui.choices(new int[]{R.string.line_solid, R.string.line_dashed, R.string.line_dotted,
                        R.string.line_blank}, b.style, new Ui.OnValue() {
                    @Override public void set(int v) { b.style = v; changed(); }
                }), ui.full(8));
        }
        TextView done = ui.button(R.string.done, true);
        done.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dismiss(); }
        });
        body.addView(done, ui.full(14));
    }

    private void input(int hint, boolean multiline) {
        input = ui.field(hint, b.text, multiline);
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int n, int m) {}
            @Override public void onTextChanged(CharSequence s, int a, int n, int m) {}
            @Override public void afterTextChanged(Editable e) {
                b.text = e.toString();
                changed();
            }
        });
        body.addView(input, ui.full(8));
    }

    private void fontAndSize() {
        body.addView(ui.slider(R.string.size, 20, 160, 4, b.size, new Ui.OnValue() {
            @Override public void set(int v) { b.size = v; changed(); }
        }), ui.full(6));
        body.addView(ui.choices(new int[]{R.string.font_sans, R.string.font_serif, R.string.font_mono, R.string.font_hand},
                b.font, new Ui.OnValue() {
                    @Override public void set(int v) { b.font = v; changed(); }
                }), ui.full(6));
    }

    private void toggles(boolean withInverted) {
        LinearLayout l = ui.row();
        l.addView(ui.toggle(R.string.bold, b.bold, new Ui.OnValue() {
            @Override public void set(int v) { b.bold = v == 1; changed(); }
        }));
        if (withInverted) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            p.leftMargin = ui.dp(10);
            l.addView(ui.toggle(R.string.inverted, b.inverted, new Ui.OnValue() {
                @Override public void set(int v) { b.inverted = v == 1; changed(); }
            }), p);
        }
        body.addView(l, ui.full(10));
    }

    private void image() {
        body.addView(ui.choices(new int[]{R.string.mode_photo, R.string.mode_line_art}, b.lineArt ? 1 : 0,
                new Ui.OnValue() {
                    @Override public void set(int v) { b.lineArt = v == 1; changed(); }
                }), ui.full(8));
        body.addView(ui.slider(R.string.brightness, -100, 100, 5, b.brightness, new Ui.OnValue() {
            @Override public void set(int v) { b.brightness = v; changed(); }
        }), ui.full(6));
        body.addView(ui.slider(R.string.contrast, -100, 100, 5, b.contrast, new Ui.OnValue() {
            @Override public void set(int v) { b.contrast = v; changed(); }
        }), ui.full(0));
        width(20);
        TextView rotate = ui.toggle(R.string.rotate, false, new Ui.OnValue() {
            @Override public void set(int v) {}
        });
        rotate.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                b.rotation = (b.rotation + 90) % 360;
                changed();
            }
        });
        LinearLayout l = ui.row();
        l.addView(rotate);
        if (!b.text.isEmpty()) {
            TextView again = ui.button(R.string.ia_again, false);
            again.setAlpha(host.canDraw() ? 1 : 0.35f);
            again.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    dismiss();
                    host.onDrawAgain(b);
                }
            });
            l.addView(again);
        }
        body.addView(l, ui.full(6));
    }

    private void width(int min) {
        body.addView(ui.slider(R.string.width, min, 100, 5, b.widthPercent, new Ui.OnValue() {
            @Override public void set(int v) { b.widthPercent = v; changed(); }
        }), ui.full(0));
    }

    private void code() {
        body.addView(ui.choices(new int[]{R.string.code_qr, R.string.code_barcode}, b.style, new Ui.OnValue() {
            @Override public void set(int v) {
                b.style = v;
                input.setHint(v == Block.QR ? R.string.hint_qr : R.string.hint_barcode);
                changed();
            }
        }), ui.full(8));
        input(b.style == Block.QR ? R.string.hint_qr : R.string.hint_barcode, false);
        width(20);
    }
}
