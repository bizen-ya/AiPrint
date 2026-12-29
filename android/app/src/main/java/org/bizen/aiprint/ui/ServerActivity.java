package org.bizen.aiprint.ui;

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
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.bizen.aiprint.R;
import org.bizen.aiprint.ia.Activity;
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
    /** Activité du serveur, relue toutes les trois secondes tant que l'écran est visible. */
    private LinearLayout live;
    private Activity activity;
    private boolean visible;
    private static final long REFRESH_MS = 3000;
    private final Runnable refresh = new Runnable() {
        @Override public void run() { readActivity(); }
    };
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
        root.addView(ui.header(R.string.menu_ia, new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        }));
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

    @Override protected void onResume() {
        super.onResume();
        visible = true;
        watch(0);
    }

    @Override protected void onPause() {
        visible = false;
        main.removeCallbacks(refresh);
        super.onPause();
    }

    private void watch(long delay) {
        main.removeCallbacks(refresh);
        if (visible && !editing && server.isReady()) main.postDelayed(refresh, delay);
    }

    private void readActivity() {
        network.execute(new Runnable() {
            @Override public void run() {
                final Activity now = server.activity();
                main.post(new Runnable() {
                    @Override public void run() {
                        if (isDestroyed()) return;
                        activity = now;
                        showActivity();
                        watch(REFRESH_MS);
                    }
                });
            }
        });
    }

    @Override protected void onDestroy() {
        network.shutdown();
        super.onDestroy();
    }

    private void show() {
        body.removeAllViews();
        int state = server.state();
        body.addView(card(state), ui.full(0));
        live = ui.column();
        body.addView(live, ui.full(0));
        showActivity();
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
            change.setBackground(ui.touchable(R.color.panel, 16));
            ui.shadow(change, 1.5f);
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
        card.setBackground(ui.round(R.color.panel, 24));
        ui.shadow(card, 1.5f);
        card.setPadding(ui.dp(16), ui.dp(12), ui.dp(8), ui.dp(12));
        ImageView i = ui.badge(R.drawable.ic_server, 5, 48);
        boolean bad = !checking && (state == Server.UNREACHABLE || state == Server.REFUSED);
        if (state != Server.OK || checking) {
            i.setBackground(ui.round(R.color.field, 15));
            i.setImageTintList(android.content.res.ColorStateList.valueOf(ui.color(bad ? R.color.danger : R.color.on_panel_soft)));
        }
        card.addView(i, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
        LinearLayout text = ui.column();
        text.setPadding(ui.dp(14), 0, ui.dp(8), 0);
        TextView t = ui.label(getString(state == Server.NONE ? R.string.server_none : state == Server.OFF ? R.string.server_off : checking ? R.string.server_checking
                : state == Server.OK ? R.string.server_ok : state == Server.REFUSED ? R.string.ia_err_code : R.string.server_down),
                17, bad ? R.color.danger : R.color.on_panel);
        t.setTypeface(ui.black());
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

    private void showActivity() {
        live.removeAllViews();
        if (activity == null || editing || checking || !server.isReady()) return;
        LinearLayout now = panel(R.string.server_activity);
        if (activity.running != null) drawing(now, activity.running, true);
        for (Activity.Drawing d : activity.waiting) drawing(now, d, false);
        if (activity.running == null && activity.waiting.isEmpty()) now.addView(ui.label(getString(R.string.server_idle), 15, R.color.on_panel_soft), ui.full(8));
        if (!activity.reason.isEmpty())
            now.addView(ui.label(getString(activity.reason.equals("gpu") ? R.string.server_wait_gpu : R.string.server_wait_memory), 14, R.color.accent), ui.full(8));
        if (!activity.devices.isEmpty()) {
            LinearLayout who = panel(R.string.server_devices);
            for (Activity.Device d : activity.devices) {
                boolean me = d.name.equals(DrawingClient.deviceName());
                line(who, me ? getString(R.string.server_this_device, d.name) : d.name, d.ago < 20 ? getString(R.string.server_now) : ago(d.ago));
            }
        }
        if (!activity.finished.isEmpty()) {
            LinearLayout done = panel(R.string.server_recent);
            for (Activity.Drawing d : activity.finished)
                line(done, name(d), (d.state.equals("done") ? getString(R.string.server_took, duration(d.seconds))
                        : getString(d.state.equals("cancelled") ? R.string.server_cancelled : R.string.server_failed)) + " · " + ago(d.ago));
        }
    }

    private LinearLayout panel(int title) {
        LinearLayout l = ui.column();
        l.setBackground(ui.round(R.color.panel, 24));
        ui.shadow(l, 1.5f);
        l.setPadding(ui.dp(18), ui.dp(14), ui.dp(18), ui.dp(16));
        TextView t = ui.label(getString(title), 17, R.color.on_panel);
        t.setTypeface(ui.black());
        l.addView(t);
        live.addView(l, ui.full(12));
        return l;
    }

    /** Un dessin en cours, avec sa barre, ou en attente. */
    private void drawing(LinearLayout to, Activity.Drawing d, boolean running) {
        line(to, name(d), running ? getString(R.string.server_left, duration(d.remaining)) : getString(R.string.server_waiting));
        if (!running) return;
        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgress(Math.round(d.progress * 100));
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(ui.color(R.color.accent)));
        to.addView(bar, ui.full(4));
    }

    private void line(LinearLayout to, String main, String detail) {
        TextView t = ui.label(main, 15, R.color.on_panel);
        t.setTypeface(ui.bold());
        to.addView(t, ui.full(10));
        to.addView(ui.label(detail, 14, R.color.on_panel_soft), ui.full(1));
    }

    private String name(Activity.Drawing d) {
        String kind = getString(d.kind.equals("fresque") ? R.string.server_kind_fresco : d.kind.equals("photo") ? R.string.server_kind_photo : R.string.server_kind_drawing);
        return d.device.isEmpty() ? kind : kind + " · " + d.device;
    }

    private String duration(int seconds) {
        return seconds < 60 ? getString(R.string.server_seconds, seconds) : getString(R.string.server_minutes, (seconds + 30) / 60);
    }

    private String ago(int seconds) {
        return seconds < 3600 ? getString(R.string.server_ago, duration(seconds))
                : getString(R.string.server_ago, getString(R.string.server_hours, seconds / 3600));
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
                        if (isDestroyed()) return;
                        show();
                        watch(0);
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
                            watch(0);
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
