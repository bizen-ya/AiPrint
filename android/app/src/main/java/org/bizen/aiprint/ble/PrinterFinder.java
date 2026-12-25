package org.bizen.aiprint.ble;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanRecord;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import java.util.List;

/** Recherche des appareils Bluetooth LE à proximité. Les droits sont demandés par l'écran. */
@SuppressLint("MissingPermission")
public final class PrinterFinder {
    public interface Listener {
        /** Appelé sur le fil principal, plusieurs fois par appareil. */
        void onDevice(BluetoothDevice device, String name);
        void onScanFailed();
    }

    private final BluetoothAdapter adapter;
    private BluetoothLeScanner scanner;
    private ScanCallback callback;

    public PrinterFinder(BluetoothAdapter adapter) { this.adapter = adapter; }

    public void start(final Listener listener) {
        stop();
        scanner = adapter.getBluetoothLeScanner();
        if (scanner == null) {
            listener.onScanFailed();
            return;
        }
        callback = new ScanCallback() {
            @Override public void onScanResult(int type, ScanResult r) {
                ScanRecord record = r.getScanRecord();
                String name = record == null ? null : record.getDeviceName();
                if (name == null) name = r.getDevice().getName();
                if (name != null && !name.trim().isEmpty()) listener.onDevice(r.getDevice(), name.trim());
            }
            @Override public void onBatchScanResults(List<ScanResult> results) {
                for (ScanResult r : results) onScanResult(0, r);
            }
            @Override public void onScanFailed(int error) {
                Journal.add("recherche refusée par Android, code " + error);
                listener.onScanFailed();
            }
        };
        scanner.startScan(null, new ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), callback);
    }

    public void stop() {
        if (scanner != null && callback != null) {
            try {
                scanner.stopScan(callback);
            } catch (IllegalStateException ignored) {
                // Bluetooth coupé entre-temps : la recherche est déjà arrêtée.
            }
        }
        callback = null;
    }
}
