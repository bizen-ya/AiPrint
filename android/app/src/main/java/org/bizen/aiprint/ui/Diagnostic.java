package org.bizen.aiprint.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Build;
import android.util.Log;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.bizen.aiprint.R;
import org.bizen.aiprint.ble.Journal;

/** Rapport technique que l'utilisateur peut lire, copier ou partager. */
final class Diagnostic {
    private Diagnostic() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("diagnostic", Context.MODE_PRIVATE);
    }

    /** Garde la trace d'un arrêt brutal pour la montrer à l'ouverture suivante. */
    static void watchCrashes(Context context) {
        final Context app = context.getApplicationContext();
        final Thread.UncaughtExceptionHandler before = Thread.getDefaultUncaughtExceptionHandler();
        if (before instanceof Handler) return;
        Thread.setDefaultUncaughtExceptionHandler(new Handler(app, before));
    }

    private static final class Handler implements Thread.UncaughtExceptionHandler {
        private final Context app;
        private final Thread.UncaughtExceptionHandler next;

        Handler(Context app, Thread.UncaughtExceptionHandler next) {
            this.app = app;
            this.next = next;
        }

        @Override public void uncaughtException(Thread t, Throwable e) {
            // commit et non apply : le processus va s'arrêter.
            prefs(app).edit().putString("crash", Journal.text() + Log.getStackTraceString(e))
                    .putBoolean("new", true).commit();
            if (next != null) next.uncaughtException(t, e);
        }
    }

    static boolean hasNewCrash(Context c) { return prefs(c).getBoolean("new", false); }

    static String report(Context c) {
        String version = "?";
        try {
            version = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException ignored) {
            // impossible : c'est notre propre paquet
        }
        StringBuilder b = new StringBuilder("AiPrint ").append(version).append(" · Android ")
                .append(Build.VERSION.RELEASE).append(" · ").append(Build.MANUFACTURER).append(' ')
                .append(Build.MODEL).append('\n');
        String[] names = Build.VERSION.SDK_INT >= 31
                ? new String[]{"BLUETOOTH_SCAN", "BLUETOOTH_CONNECT"} : new String[]{"ACCESS_FINE_LOCATION"};
        for (String n : names) b.append(n).append(" : ").append(c.checkSelfPermission("android.permission." + n)
                == PackageManager.PERMISSION_GRANTED ? "accordé" : "refusé").append('\n');
        String log = Journal.text();
        b.append('\n').append(log.isEmpty() ? "Aucun essai depuis l'ouverture.\n" : log);
        String crash = prefs(c).getString("crash", null);
        if (crash != null) b.append("\nDernier arrêt brutal :\n").append(crash);
        return b.toString();
    }

    static void show(final Activity a) {
        final String report = report(a);
        prefs(a).edit().putBoolean("new", false).apply();
        Ui ui = new Ui(a);
        LinearLayout l = ui.column();
        l.setPadding(ui.dp(24), ui.dp(8), ui.dp(24), 0);
        l.addView(ui.label(a.getString(R.string.diagnostic_hint), 14, R.color.on_panel_soft));
        TextView t = ui.label(report, 12, R.color.on_panel);
        t.setTypeface(Typeface.MONOSPACE);
        t.setTextIsSelectable(true);
        l.addView(t, ui.full(12));
        ScrollView s = new ScrollView(a);
        s.addView(l);
        new AlertDialog.Builder(a).setTitle(R.string.menu_diagnostic).setView(s)
                .setNegativeButton(R.string.close, null)
                .setNeutralButton(R.string.copy, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) {
                        ((ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE))
                                .setPrimaryClip(ClipData.newPlainText("AiPrint", report));
                        Toast.makeText(a, R.string.copied, Toast.LENGTH_SHORT).show();
                    }
                })
                .setPositiveButton(R.string.share, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) {
                        a.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                                .putExtra(Intent.EXTRA_TEXT, report), null));
                    }
                }).show();
    }
}
