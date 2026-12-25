package org.bizen.aiprint.ui;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.view.WindowManager;
import org.bizen.aiprint.R;
import org.bizen.aiprint.ble.PrintController;
import org.bizen.aiprint.ble.PrintException;
import org.bizen.aiprint.ble.PrintJob;
import org.bizen.aiprint.printer.MonoImage;
import org.bizen.aiprint.printer.PrinterModel;
import org.bizen.aiprint.printer.PrinterStatus;

/** Tout ce qui entoure une impression : autorisations, choix de l'imprimante, avancement, erreurs. */
final class PrintFlow {
    interface Host {
        void onBusy(boolean busy);
        /** percent vaut -1 quand l'avancement n'est pas mesurable. */
        void onStep(int messageRes, int percent);
        void onMessage(int messageRes);
        void onPrinterChanged();
    }

    /** Fournit l'image au dernier moment, à la largeur de l'imprimante choisie ; null pour renoncer. */
    interface Source {
        MonoImage image();
    }

    static final int REQ_PERMISSION = 1, REQ_BLUETOOTH = 2;

    private final Activity activity;
    private final Prefs prefs;
    private final Host host;
    private final BluetoothAdapter adapter;
    private final PrintController printing;
    /** À reprendre une fois l'autorisation donnée ou le Bluetooth allumé. */
    private Runnable afterBluetooth;
    private PrinterStatus status;

    PrintFlow(Activity activity, Prefs prefs, Host host) {
        this.activity = activity;
        this.prefs = prefs;
        this.host = host;
        BluetoothManager bm = (BluetoothManager) activity.getSystemService(Context.BLUETOOTH_SERVICE);
        adapter = bm == null ? null : bm.getAdapter();
        printing = new PrintController(activity, adapter);
    }

    boolean isBusy() { return printing.isBusy(); }

    void cancel() { printing.cancel(); }

    /** Nom court de l'imprimante, avec sa batterie si elle est connue ; null si aucune n'est choisie. */
    String printerName() {
        if (prefs.printerAddress() == null) return null;
        String name = prefs.printerModel().label.replace("Phomemo ", "");
        return status == null || status.batteryPercent == null ? name
                : activity.getString(R.string.printer_battery, name, status.batteryPercent);
    }

    void showPrinter() {
        if (isBusy()) return;
        if (prefs.printerAddress() == null) {
            choosePrinter(null);
            return;
        }
        new AlertDialog.Builder(activity).setTitle(PrinterDialog.describe(activity, prefs.printerModel()))
                .setMessage(status == null ? "" : describe(status))
                .setPositiveButton(R.string.printer_check, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) { check(); }
                })
                .setNeutralButton(R.string.printer_change, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) { choosePrinter(null); }
                })
                .setNegativeButton(R.string.close, null).show();
    }

    private String describe(PrinterStatus s) {
        String unknown = activity.getString(R.string.state_unknown);
        if (s.batteryPercent == null && s.paperPresent == null && s.firmware == null)
            return activity.getString(R.string.printer_connected_no_state);
        return activity.getString(R.string.printer_state,
                s.batteryPercent == null ? unknown : s.batteryPercent + " %",
                s.paperPresent == null ? unknown
                        : activity.getString(s.paperPresent ? R.string.state_paper_ok : R.string.state_paper_out),
                s.coverClosed == null ? unknown
                        : activity.getString(s.coverClosed ? R.string.state_cover_closed : R.string.state_cover_open),
                s.firmware == null ? unknown : s.firmware);
    }

    /** Choisit l'imprimante, puis exécute {@code next} s'il y en a un. */
    private void choosePrinter(final Runnable next) {
        withBluetooth(new Runnable() {
            @Override public void run() {
                new PrinterDialog(activity, adapter, new PrinterDialog.OnChosen() {
                    @Override public void onChosen(String address, PrinterModel model) {
                        prefs.setPrinter(address, model);
                        status = null;
                        host.onPrinterChanged();
                        if (next == null) check();
                        else next.run();
                    }
                    @Override public void onSearchFailed() {
                        error(new PrintException(R.string.err_not_found), null, null);
                    }
                }).show();
            }
        });
    }

    private PrintController.Request request() {
        PrintController.Request r = new PrintController.Request();
        r.model = prefs.printerModel();
        r.address = prefs.printerAddress();
        r.feedLines = prefs.feedLines();
        r.extraDelayMs = prefs.slow() ? 30 : 0;
        return r;
    }

    private void check() {
        withBluetooth(new Runnable() {
            @Override public void run() { launch(request(), null, 1); }
        });
    }

    void print(Source source, int copies) { print(source, copies, false); }

    private void print(final Source source, final int copies, final boolean force) {
        if (isBusy() || activity.isDestroyed()) return;
        if (prefs.printerAddress() == null) {
            choosePrinter(new Runnable() {
                @Override public void run() { print(source, copies, force); }
            });
            return;
        }
        withBluetooth(new Runnable() {
            @Override public void run() {
                PrintController.Request r = request();
                r.image = source.image();
                if (r.image == null) return;
                r.copies = copies;
                r.force = force;
                launch(r, source, copies);
            }
        });
    }

    private void launch(final PrintController.Request r, final Source source, final int copies) {
        if (isBusy()) return;
        busy(true);
        printing.start(r, new PrintController.Listener() {
            @Override public void onStep(int messageRes, int percent) { host.onStep(messageRes, percent); }
            @Override public void onStatus(PrinterStatus s) {
                status = s;
                host.onPrinterChanged();
            }
            @Override public void onDone(PrintJob.Result result) {
                if (activity.isDestroyed()) return;
                busy(false);
                if (r.image == null) {
                    if (result == null) showPrinter();
                } else if (result == PrintJob.Result.FINISHED) host.onMessage(R.string.result_done);
                else if (result == PrintJob.Result.CANCELLED) host.onMessage(R.string.result_cancelled);
                else host.onMessage(R.string.result_unconfirmed);
            }
            @Override public void onError(PrintException e) {
                if (activity.isDestroyed()) return;
                busy(false);
                error(e, new Runnable() {
                    @Override public void run() {
                        if (source == null) check();
                        else print(source, copies, false);
                    }
                }, new Runnable() {
                    @Override public void run() { print(source, copies, true); }
                });
            }
        });
    }

    private void busy(boolean on) {
        host.onBusy(on);
        // Android peut couper le Bluetooth d'une application mise en veille au milieu d'un ticket.
        if (on) activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    private void error(PrintException e, final Runnable retry, final Runnable force) {
        AlertDialog.Builder b = new AlertDialog.Builder(activity).setTitle(R.string.error_title)
                .setMessage(e.messageRes).setNegativeButton(R.string.close, null);
        if (retry != null) b.setPositiveButton(R.string.retry, new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int i) { retry.run(); }
        });
        if (e.canForce && force != null) b.setNeutralButton(R.string.print_anyway, new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int i) { force.run(); }
        });
        else b.setNeutralButton(R.string.menu_diagnostic, new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int i) { Diagnostic.show(activity); }
        });
        b.show();
    }

    // ---- Autorisations et Bluetooth

    private static String[] permissions() {
        return Build.VERSION.SDK_INT >= 31
                ? new String[]{Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT}
                : new String[]{Manifest.permission.ACCESS_FINE_LOCATION};
    }

    @SuppressLint("MissingPermission")
    private void withBluetooth(Runnable next) {
        if (adapter == null) {
            error(new PrintException(R.string.err_no_bluetooth), null, null);
            return;
        }
        for (String p : permissions()) {
            if (activity.checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) {
                afterBluetooth = next;
                activity.requestPermissions(permissions(), REQ_PERMISSION);
                return;
            }
        }
        if (!adapter.isEnabled()) {
            afterBluetooth = next;
            activity.startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE), REQ_BLUETOOTH);
            return;
        }
        if (Build.VERSION.SDK_INT < 31) {
            LocationManager lm = (LocationManager) activity.getSystemService(Context.LOCATION_SERVICE);
            if (lm != null && !lm.isLocationEnabled()) {
                settingsDialog(R.string.err_location, new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
                return;
            }
        }
        next.run();
    }

    /** À appeler depuis onRequestPermissionsResult de l'écran. */
    void onPermissions(int request, int[] results) {
        if (request != REQ_PERMISSION) return;
        Runnable next = afterBluetooth;
        afterBluetooth = null;
        boolean ok = results.length > 0;
        for (int r : results) ok &= r == PackageManager.PERMISSION_GRANTED;
        if (ok && next != null) withBluetooth(next);
        else if (!ok) settingsDialog(R.string.err_permission, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", activity.getPackageName(), null)));
    }

    /** À appeler depuis onActivityResult de l'écran. */
    void onResult(int request, int result) {
        if (request != REQ_BLUETOOTH) return;
        Runnable next = afterBluetooth;
        afterBluetooth = null;
        if (result == Activity.RESULT_OK && next != null) next.run();
    }

    private void settingsDialog(int message, final Intent settings) {
        new AlertDialog.Builder(activity).setTitle(R.string.error_title).setMessage(message)
                .setNegativeButton(R.string.close, null)
                .setPositiveButton(R.string.open_settings, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) { activity.startActivity(settings); }
                }).show();
    }
}
