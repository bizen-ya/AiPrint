package org.bizen.aiprint.ui;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.InputFilter;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.bizen.aiprint.R;
import org.bizen.aiprint.ia.DrawingClient;
import org.bizen.aiprint.ia.DrawingClient.DrawingException;
import org.bizen.aiprint.ia.FetchService;
import org.bizen.aiprint.ia.Pending;

/**
 * Création de vignettes par le serveur. Une demande prend quelques minutes : son numéro est gardé,
 * et on la retrouve même si l'application a été fermée entre-temps.
 */
final class Vignettes {
    interface Host {
        /** text est null quand il n'y a plus de vignette en cours ; minutes vaut -1 tant qu'on l'ignore. */
        void onVignetteProgress(String text, int minutes);
        /** L'image est déjà dans la galerie de ce mode. */
        void onVignetteReady(String file);
        void onVignetteError(int messageRes);
    }

    private static final long POLL_MS = 3000;
    private static final int REQ_NOTIFY = 40;

    private final Activity activity;
    private final Host host;
    private final Ui ui;
    /** Adresse et code du serveur. */
    private final SharedPreferences prefs;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService network = Executors.newSingleThreadExecutor();
    private final String slot;
    private final Pending pending;
    private boolean visible;
    private Characters characters;

    /** slot : Pending.NORMAL ou Pending.KIDS, pour distinguer la demande de chaque mode. */
    Vignettes(Activity activity, Host host, String slot) {
        this.slot = slot;
        pending = new Pending(activity, slot);
        this.activity = activity;
        this.host = host;
        ui = new Ui(activity);
        prefs = activity.getSharedPreferences("service", Context.MODE_PRIVATE);
    }

    /** Vrai si un adulte a réglé l'adresse du serveur. */
    boolean isReady() { return prefs.getString("code", null) != null; }


    void resume() {
        visible = true;
        FetchService.setWatched(slot, true);
        FetchService.clearNotification(activity, slot);
        if (pending.takeFailure()) host.onVignetteError(R.string.ia_err_failed);
        deliver();
        if (isDrawing()) {
            host.onVignetteProgress(activity.getString(R.string.ia_wait), 0);
            poll();
        }
    }

    void pause() {
        visible = false;
        FetchService.setWatched(slot, false);
        main.removeCallbacks(poll);
        FetchService.schedule(activity, slot);
    }

    void close() { network.shutdown(); }

    /** Personnage d'après une photo, si le serveur est réglé et libre. */
    private void askPhoto() {
        if (characters != null) characters.choose();
    }

    void setCharacters(Characters c) { characters = c; }

    /** Demande une description, après avoir réglé l'adresse du serveur si besoin. */
    void ask(String description, int style) {
        if (isDrawing()) {
            host.onVignetteError(R.string.ia_one_at_a_time);
            return;
        }
        if (!isReady()) {
            configure(description, style);
            return;
        }
        final int[] chosen = {style};
        LinearLayout l = ui.column();
        l.setPadding(ui.dp(24), ui.dp(12), ui.dp(24), 0);
        final EditText field = ui.field(R.string.ia_hint, description, true);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(400)});
        l.addView(field);
        l.addView(ui.choices(new int[]{R.string.ia_style_line, R.string.ia_style_cute, R.string.ia_style_engraving,
                R.string.ia_style_icon}, style, new Ui.OnValue() {
            @Override public void set(int v) { chosen[0] = v; }
        }), ui.full(12));
        l.addView(ui.label(activity.getString(R.string.ia_private), 13, R.color.on_panel_soft), ui.full(12));
        final AlertDialog d = dialog(R.string.ia_title, l, R.string.ia_create)
                .setNeutralButton(R.string.ia_photo, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface x, int i) { askPhoto(); }
                }).create();
        d.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override public void onShow(DialogInterface x) {
                d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        String text = field.getText().toString().trim();
                        if (text.isEmpty()) {
                            field.setError(activity.getString(R.string.ia_empty));
                            return;
                        }
                        d.dismiss();
                        create(text, chosen[0]);
                    }
                });
            }
        });
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        field.requestFocus();
        d.show();
    }

    private AlertDialog.Builder dialog(int title, View content, int action) {
        ScrollView s = new ScrollView(activity);
        s.addView(content);
        return new AlertDialog.Builder(activity).setTitle(title).setView(s)
                .setNegativeButton(R.string.cancel, null).setPositiveButton(action, null);
    }

    void configure() { configure(null, 0); }

    /** Réglage de l'adresse et du code ; ensuite, reprend la vignette demandée s'il y en a une. */
    private void configure(final String description, final int style) {
        LinearLayout l = ui.column();
        l.setPadding(ui.dp(24), ui.dp(8), ui.dp(24), 0);
        l.addView(ui.label(activity.getString(R.string.ia_setup), 14, R.color.on_panel_soft));
        final EditText address = ui.field(R.string.ia_address, prefs.getString("address", ""), false);
        address.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        l.addView(address, ui.full(12));
        final EditText code = ui.field(R.string.ia_code, prefs.getString("code", ""), false);
        code.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        l.addView(code, ui.full(10));
        final AlertDialog d = dialog(R.string.ia_setup_title, l, R.string.ia_save).create();
        d.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override public void onShow(DialogInterface x) {
                final View save = d.getButton(AlertDialog.BUTTON_POSITIVE);
                save.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        final String url = DrawingClient.cleanAddress(address.getText().toString());
                        final String key = code.getText().toString().trim();
                        if (url == null) {
                            address.setError(activity.getString(R.string.ia_err_address));
                            return;
                        }
                        save.setEnabled(false);
                        network.execute(new Runnable() {
                            @Override public void run() {
                                Integer error = null;
                                try {
                                    new DrawingClient(url, key).check();
                                } catch (DrawingException e) {
                                    error = e.messageRes;
                                }
                                final Integer failed = error;
                                main.post(new Runnable() {
                                    @Override public void run() {
                                        if (activity.isDestroyed() || !d.isShowing()) return;
                                        save.setEnabled(true);
                                        if (failed != null) {
                                            EditText wrong = failed == R.string.ia_err_code ? code : address;
                                            wrong.requestFocus();
                                            wrong.setError(activity.getString(failed));
                                            return;
                                        }
                                        prefs.edit().putString("address", url).putString("code", key).apply();
                                        d.dismiss();
                                        if (description != null) ask(description, style);
                                    }
                                });
                            }
                        });
                    }
                });
            }
        });
        d.show();
    }

    boolean isDrawing() { return pending.id() != null; }

    void create(final String description, final int style) {
        send(description, style, new Request() {
            @Override public DrawingClient.State send(DrawingClient c) throws DrawingException {
                return c.create(description, DrawingClient.STYLES[style]);
            }
        });
    }

    /** Personnage d'après une photo. */
    void create(final byte[] jpeg, final String style) {
        send("", 0, new Request() {
            @Override public DrawingClient.State send(DrawingClient c) throws DrawingException {
                return c.createCharacter(jpeg, style);
            }
        });
    }

    private interface Request {
        DrawingClient.State send(DrawingClient c) throws DrawingException;
    }

    private void send(final String description, final int style, final Request request) {
        askToNotify();
        host.onVignetteProgress(activity.getString(R.string.ia_sending), -1);
        final DrawingClient client = pending.client();
        network.execute(new Runnable() {
            @Override public void run() {
                try {
                    DrawingClient.State s = request.send(client);
                    pending.start(s, description, style);
                    FetchService.schedule(activity.getApplicationContext(), slot);
                    progress(s);
                    schedule();
                } catch (DrawingException e) {
                    fail(e.messageRes);
                }
            }
        });
    }

    private final Runnable poll = new Runnable() {
        @Override public void run() { poll(); }
    };

    private void schedule() {
        main.post(new Runnable() {
            @Override public void run() {
                main.removeCallbacks(poll);
                if (visible) main.postDelayed(poll, POLL_MS);
            }
        });
    }

    private void poll() {
        if (!isDrawing() || !visible) {
            deliver();
            return;
        }
        network.execute(new Runnable() {
            @Override public void run() {
                Pending.Result r = pending.fetch();
                if (r.error != 0) {
                    fail(r.error);
                    return;
                }
                if (r.state != null && r.again) progress(r.state);
                if (r.again) schedule();
                else main.post(new Runnable() {
                    @Override public void run() { deliver(); }
                });
            }
        });
    }

    /** Montre l'image arrivée, par cet écran ou par la tâche de fond. Écran caché : ce sera à son retour. */
    private void deliver() {
        if (!visible || activity.isDestroyed()) return;
        String file = pending.takeUnseen();
        if (file == null) return;
        host.onVignetteProgress(null, 0);
        host.onVignetteReady(file);
    }

    /** L'image de l'annonce est déjà affichée. */
    void seen() { pending.takeUnseen(); }

    /** Une seule fois : l'autorisation d'annoncer les images terminées en arrière-plan. */
    private void askToNotify() {
        if (Build.VERSION.SDK_INT < 33 || prefs.getBoolean("notify_asked", false)
                || activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return;
        prefs.edit().putBoolean("notify_asked", true).apply();
        activity.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFY);
    }

    private void progress(DrawingClient.State s) {
        final int minutes = s.remainingSeconds < 60 ? 0 : (s.remainingSeconds + 59) / 60;
        final String text = s.remainingSeconds < 60 ? activity.getString(R.string.ia_soon)
                : activity.getString(R.string.ia_minutes, minutes);
        main.post(new Runnable() {
            @Override public void run() { if (!activity.isDestroyed() && isDrawing()) host.onVignetteProgress(text, minutes); }
        });
    }

    void fail(final int message) {
        main.post(new Runnable() {
            @Override public void run() {
                if (activity.isDestroyed()) return;
                host.onVignetteProgress(null, 0);
                host.onVignetteError(message);
            }
        });
    }

    void cancel() {
        final String id = pending.id();
        pending.forget();
        FetchService.cancel(activity, slot);
        host.onVignetteProgress(null, 0);
        if (id == null) return;
        final DrawingClient client = pending.client();
        network.execute(new Runnable() {
            @Override public void run() {
                try {
                    client.delete(id);
                } catch (DrawingException ignored) {
                    // elle sera effacée par le serveur
                }
            }
        });
    }
}
