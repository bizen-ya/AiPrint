package org.bizen.aiprint.ui;

import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.bizen.aiprint.R;
import org.bizen.aiprint.ia.DrawingClient;
import org.bizen.aiprint.ia.DrawingClient.DrawingException;
import org.bizen.aiprint.ia.Server;

/** Réglage du serveur de dessins : son état, la connexion et la déconnexion. */
public final class ServerActivity extends LocalizedActivity {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService network = Executors.newSingleThreadExecutor();
    private Ui ui;
    private Server server;
    private LinearLayout body;
    /** Vrai quand on change l'adresse ou le code d'un serveur déjà réglé. */
    private boolean editing;
    /** Vrai pendant qu'on interroge le serveur. */
    private boolean checking;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        ui = new Ui(this);
        server = new Server(this);
        LinearLayout root = ui.column();
        LinearLayout bar = ui.row();
        bar.setBackgroundColor(ui.color(R.color.panel));
        bar.setPadding(ui.dp(4), ui.dp(4), ui.dp(8), ui.dp(4));
        View back = ui.icon(R.drawable.ic_back, R.string.kids_back, R.color.on_panel);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        bar.addView(back);
        TextView title = ui.label(getString(R.string.menu_ia), 20, R.color.on_panel);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setPadding(ui.dp(8), 0, 0, 0);
        bar.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        root.addView(bar);
        ScrollView scroll = new ScrollView(this);
        LinearLayout desk = ui.column();
        desk.setGravity(Gravity.CENTER_HORIZONTAL);
        body = ui.column();
        body.setPadding(ui.dp(16), ui.dp(16), ui.dp(16), ui.dp(24));
        desk.addView(body, new LinearLayout.LayoutParams(Math.min(ui.dp(560), getResources().getDisplayMetrics().widthPixels),
                ViewGroup.LayoutParams.WRAP_CONTENT));
        scroll.addView(desk);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        show();
        if (server.state() != Server.NONE && server.state() != Server.OFF) check();
    }

    @Override protected void onDestroy() {
        network.shutdown();
        super.onDestroy();
    }

    private void show() {
        body.removeAllViews();
        int state = server.state();
        body.addView(card(state), ui.full(0));
        if (state == Server.OFF && !editing) {
            TextView on = ui.button(R.string.server_reconnect, true);
            on.setMinHeight(ui.dp(52));
            on.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { reconnect(); }
            });
            body.addView(on, ui.full(14));
        }
        if (state == Server.NONE || editing) {
            form();
        } else {
            TextView change = ui.button(R.string.server_change, false);
            change.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    editing = true;
                    show();
                }
            });
            body.addView(change, ui.full(8));
        }
        body.addView(ui.label(getString(R.string.server_uses), 15, R.color.on_panel_soft), ui.full(18));
    }

    /** État de la connexion, avec l'icône pour se déconnecter. */
    private View card(int state) {
        LinearLayout card = ui.row();
        card.setBackground(ui.round(R.color.panel, 16));
        card.setPadding(ui.dp(16), ui.dp(12), ui.dp(8), ui.dp(12));
        ImageView i = new ImageView(this);
        i.setImageResource(R.drawable.ic_server);
        boolean bad = !checking && (state == Server.UNREACHABLE || state == Server.REFUSED);
        i.setImageTintList(android.content.res.ColorStateList.valueOf(
                ui.color(bad ? R.color.danger : state == Server.NONE || state == Server.OFF ? R.color.on_panel_soft : R.color.accent)));
        card.addView(i, new LinearLayout.LayoutParams(ui.dp(32), ui.dp(32)));
        LinearLayout text = ui.column();
        text.setPadding(ui.dp(14), 0, ui.dp(8), 0);
        TextView t = ui.label(getString(state == Server.NONE ? R.string.server_none : state == Server.OFF ? R.string.server_off : checking ? R.string.server_checking
                : state == Server.OK ? R.string.server_ok : state == Server.REFUSED ? R.string.ia_err_code : R.string.server_down),
                17, bad ? R.color.danger : R.color.on_panel);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        text.addView(t);
        if (state != Server.NONE) text.addView(ui.label(server.address().replace("https://", ""), 14, R.color.on_panel_soft), ui.full(2));
        if (bad) {
            TextView again = ui.button(R.string.retry, false);
            again.setPadding(0, 0, ui.dp(18), 0);
            again.setGravity(Gravity.CENTER_VERTICAL);
            again.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { check(); }
            });
            text.addView(again, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        card.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        if (state != Server.NONE) {
            final boolean on = state != Server.OFF;
            View off = ui.icon(R.drawable.ic_disconnect, on ? R.string.server_disconnect : R.string.server_reconnect,
                    on ? R.color.danger : R.color.accent);
            off.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (!on) {
                        reconnect();
                        return;
                    }
                    server.disconnect();
                    show();
                }
            });
            card.addView(off);
        }
        return card;
    }

    private void reconnect() {
        server.reconnect();
        editing = false;
        check();
    }

    private void check() {
        checking = true;
        show();
        network.execute(new Runnable() {
            @Override public void run() {
                server.check();
                main.post(new Runnable() {
                    @Override public void run() {
                        checking = false;
                        if (!isDestroyed()) show();
                    }
                });
            }
        });
    }

    private void form() {
        body.addView(ui.label(getString(R.string.ia_setup), 15, R.color.on_panel), ui.full(18));
        final EditText address = ui.field(R.string.ia_address, server.address(), false);
        address.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        body.addView(address, ui.full(12));
        final EditText code = ui.field(R.string.ia_code, "", false);
        code.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        body.addView(code, ui.full(10));
        final TextView connect = ui.button(R.string.server_connect, true);
        connect.setMinHeight(ui.dp(52));
        connect.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { connect(address, code, connect); }
        });
        body.addView(connect, ui.full(14));
    }

    private void connect(final EditText address, final EditText code, final View button) {
        final String url = DrawingClient.cleanAddress(address.getText().toString());
        final String key = code.getText().toString().trim();
        if (url == null || key.isEmpty()) {
            EditText wrong = url == null ? address : code;
            wrong.requestFocus();
            wrong.setError(getString(url == null ? R.string.ia_err_address : R.string.ia_code));
            return;
        }
        button.setEnabled(false);
        button.setAlpha(0.5f);
        network.execute(new Runnable() {
            @Override public void run() {
                int error = 0;
                try {
                    new DrawingClient(url, key).check();
                    server.connect(url, key);
                } catch (DrawingException e) {
                    error = e.messageRes;
                }
                final int failed = error;
                main.post(new Runnable() {
                    @Override public void run() {
                        if (isDestroyed()) return;
                        if (failed == 0) {
                            getSystemService(android.view.inputmethod.InputMethodManager.class)
                                    .hideSoftInputFromWindow(body.getWindowToken(), 0);
                            editing = false;
                            show();
                            return;
                        }
                        button.setEnabled(true);
                        button.setAlpha(1);
                        EditText wrong = failed == R.string.ia_err_code ? code : address;
                        wrong.requestFocus();
                        wrong.setError(getString(failed));
                    }
                });
            }
        });
    }
}
