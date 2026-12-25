package org.bizen.aiprint.ui;

import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.app.Dialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.content.DialogInterface;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bizen.aiprint.R;
import org.bizen.aiprint.ble.Journal;
import org.bizen.aiprint.ble.PrintController;
import org.bizen.aiprint.ble.PrinterFinder;
import org.bizen.aiprint.printer.PrinterCatalog;
import org.bizen.aiprint.printer.PrinterModel;

/** Recherche et choix de l'imprimante. */
@SuppressLint("MissingPermission")
final class PrinterDialog {
    interface OnChosen {
        void onChosen(String address, PrinterModel model);
        void onSearchFailed();
    }

    private final Context c;
    private final Ui ui;
    private final OnChosen onChosen;
    private final PrinterFinder finder;
    private final Map<String, String> devices = new LinkedHashMap<>();
    private final Set<String> paired = new HashSet<>();
    private final BluetoothAdapter adapter;
    private final LinearLayout list;
    private final TextView help;
    private final TextView showAll;
    private boolean all;
    private Dialog dialog;

    PrinterDialog(Context c, BluetoothAdapter adapter, OnChosen onChosen) {
        this.c = c;
        this.adapter = adapter;
        this.onChosen = onChosen;
        ui = new Ui(c);
        finder = new PrinterFinder(adapter);
        help = ui.label(c.getString(R.string.printer_searching), 15, R.color.on_panel_soft);
        list = ui.column();
        showAll = ui.button(R.string.printer_show_all, false);
    }

    void show() {
        LinearLayout root = ui.column();
        root.setPadding(ui.dp(24), ui.dp(12), ui.dp(24), 0);
        root.addView(help);
        root.addView(list, ui.full(8));
        root.addView(new ProgressBar(c, null, android.R.attr.progressBarStyleHorizontal) {{ setIndeterminate(true); }}, ui.full(8));
        root.addView(showAll, ui.full(4));
        showAll.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                all = true;
                showAll.setVisibility(View.GONE);
                refresh();
            }
        });
        ScrollView scroll = new ScrollView(c);
        scroll.addView(root);
        dialog = new AlertDialog.Builder(c).setTitle(R.string.printer_title).setView(scroll)
                .setNegativeButton(R.string.cancel, null).create();
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface d) { finder.stop(); }
        });
        dialog.show();
        for (BluetoothDevice d : adapter.getBondedDevices()) {
            Journal.add("associé au téléphone : " + d.getName() + ", type " + d.getType());
            if (d.getName() != null) {
                paired.add(d.getAddress());
                add(d.getAddress(), d.getName());
            }
        }
        finder.start(new PrinterFinder.Listener() {
            @Override public void onDevice(BluetoothDevice device, String name) { 
                PrintController.remember(device);
                add(device.getAddress(), name);
            }
            @Override public void onScanFailed() {
                dialog.dismiss();
                onChosen.onSearchFailed();
            }
        });
    }

    void add(String address, String name) {
        if (name.equals(devices.put(address, name))) return;
        PrinterModel m = PrinterCatalog.byBluetoothName(name);
        Journal.add("vu : " + name + " (" + (m == null ? "inconnu" : m.id) + ")");
        refresh();
    }

    private void refresh() {
        list.removeAllViews();
        for (Map.Entry<String, String> e : devices.entrySet()) {
            final String address = e.getKey();
            final PrinterModel model = PrinterCatalog.byBluetoothName(e.getValue());
            if (model == null && !all) continue;
            LinearLayout row = ui.column();
            row.setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12));
            row.setBackground(ui.touchable(R.color.field, 12));
            row.setAccessibilityDelegate(new Ui.ButtonRole());
            row.addView(ui.label(e.getValue(), 16, R.color.on_panel));
            row.addView(ui.label((model == null ? address : describe(c, model))
                    + (paired.contains(address) ? " · " + c.getString(R.string.printer_paired) : ""), 13, R.color.on_panel_soft));
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    dialog.dismiss();
                    if (model != null) onChosen.onChosen(address, model);
                    else askModel(address);
                }
            });
            list.addView(row, ui.full(8));
        }
        help.setText(all ? R.string.printer_all
                : list.getChildCount() > 0 ? R.string.printer_found : R.string.printer_searching);
    }

    private void askModel(final String address) {
        final List<PrinterModel> models = PrinterCatalog.MODELS;
        CharSequence[] names = new CharSequence[models.size()];
        for (int i = 0; i < names.length; i++) names[i] = describe(c, models.get(i));
        new AlertDialog.Builder(c).setTitle(R.string.printer_which_model)
                .setItems(names, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) { onChosen.onChosen(address, models.get(i)); }
                }).show();
    }

    static String describe(Context c, PrinterModel m) {
        return m == PrinterCatalog.defaultModel() ? m.label : c.getString(R.string.printer_untested, m.label);
    }
}
