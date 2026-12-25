package org.bizen.aiprint.ble;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.bizen.aiprint.R;
import org.bizen.aiprint.printer.MonoImage;
import org.bizen.aiprint.printer.PrinterCatalog;
import org.bizen.aiprint.printer.PrinterModel;
import org.bizen.aiprint.printer.PrinterStatus;

/** Trouve l'imprimante choisie, s'y connecte et imprime. Rappels sur le fil principal. */
@SuppressLint("MissingPermission")
public final class PrintController {
    public interface Listener {
        /** percent vaut -1 quand l'avancement n'est pas mesurable. */
        void onStep(int messageRes, int percent);
        void onStatus(PrinterStatus status);
        /** result est null quand on ne faisait que lire l'état. */
        void onDone(PrintJob.Result result);
        void onError(PrintException error);
    }

    public static final class Request {
        public PrinterModel model;
        public String address;
        /** null : lire l'état sans imprimer. */
        public MonoImage image;
        public int copies = 1;
        public int feedLines;
        public int extraDelayMs;
        /** Imprimer même si l'imprimante signale un problème. */
        public boolean force;
    }

    private static final long SCAN_MS = 8000;

    private final Context context;
    private final BluetoothAdapter adapter;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile PrintJob job;
    private volatile PrinterLink openLink;
    private Thread thread;

    public PrintController(Context context, BluetoothAdapter adapter) {
        this.context = context.getApplicationContext();
        this.adapter = adapter;
    }

    public boolean isBusy() { return thread != null; }

    public void cancel() {
        PrintJob j = job;
        if (j != null) j.cancel();
        // Si l'imprimante ne répond plus, l'envoi reste bloqué : on finit par couper la liaison.
        final PrinterLink stuck = openLink;
        if (stuck != null) main.postDelayed(new Runnable() {
            @Override public void run() { if (openLink == stuck) stuck.close(); }
        }, 8000);
    }

    public void start(final Request request, final Listener listener) {
        if (isBusy()) return;
        final PrintJob current = new PrintJob(request.model, request.extraDelayMs);
        job = current;
        Thread t = new Thread("impression") {
            @Override public void run() {
                PrintException error = null;
                PrintJob.Result result = null;
                try {
                    result = work(request, current, listener);
                } catch (PrintException e) {
                    error = e;
                } catch (InterruptedException e) {
                    result = PrintJob.Result.CANCELLED;
                } catch (SecurityException e) {
                    Journal.add("refus d'Android : " + e.getMessage());
                    error = new PrintException(R.string.err_permission);
                }
                if (error != null) Journal.add("échec : " + context.getString(error.messageRes));
                else Journal.add("résultat : " + (result == null ? "état lu" : result));
                final PrintException failed = error;
                final PrintJob.Result finished = result;
                main.post(new Runnable() {
                    @Override public void run() {
                        thread = null;
                        job = null;
                        listener.onStatus(current.status());
                        if (failed != null) listener.onError(failed);
                        else listener.onDone(finished);
                    }
                });
            }
        };
        thread = t;
        t.start();
    }

    private PrintJob.Result work(Request r, PrintJob current, final Listener listener)
            throws PrintException, InterruptedException {
        PrinterLink link = connect(r, current, listener);
        openLink = link;
        try {
            current.queryStatus(link);
            if (r.image == null) return null;
            if (!r.force) current.requireReady();
            return current.print(link, r.image, r.copies, r.feedLines, new PrintJob.Progress() {
                private int last = -1;
                @Override public void onProgress(int percent) {
                    if (percent != last) step(listener, R.string.step_print, percent);
                    last = percent;
                }
            });
        } finally {
            openLink = null;
            link.close();
        }
    }

    private void step(final Listener listener, final int res, final int percent) {
        main.post(new Runnable() {
            @Override public void run() { listener.onStep(res, percent); }
        });
    }

    /** Appareils vus par la recherche à l'écran : inutile de les chercher de nouveau. */
    private static final Map<String, BluetoothDevice> SEEN = new ConcurrentHashMap<>();

    public static void remember(BluetoothDevice device) { SEEN.put(device.getAddress(), device); }

    /**
     * Une imprimante associée au téléphone répond en Bluetooth classique, les autres en LE.
     * Si la première voie échoue, on essaie la seconde.
     */
    private PrinterLink connect(Request r, PrintJob current, Listener listener)
            throws PrintException, InterruptedException {
        BluetoothDevice paired = paired(r);
        Journal.add(r.model.label + " ; associée au téléphone : " + (paired != null));
        if (paired != null) {
            step(listener, R.string.step_connect, -1);
            try {
                return SppLink.open(paired, current);
            } catch (PrintException e) {
                Journal.add("on essaie en LE");
            }
        }
        step(listener, R.string.step_search, -1);
        BluetoothDevice device = SEEN.get(r.address);
        if (device == null) device = find(r);
        if (device == null) device = paired;
        Journal.add("LE : appareil trouvé : " + (device != null));
        if (device == null) throw new PrintException(R.string.err_not_found);
        step(listener, R.string.step_connect, -1);
        try {
            return BleLink.open(context, device, r.model.driver, current);
        } catch (PrintException e) {
            SEEN.remove(r.address);
            throw e;
        }
    }

    private BluetoothDevice paired(Request r) {
        BluetoothDevice sameModel = null;
        for (BluetoothDevice d : adapter.getBondedDevices()) {
            if (d.getType() == BluetoothDevice.DEVICE_TYPE_LE) continue;
            if (d.getAddress().equals(r.address)) return d;
            if (PrinterCatalog.byBluetoothName(d.getName()) == r.model) sameModel = d;
        }
        return sameModel;
    }

    /** Android se connecte mal à une adresse LE qu'il n'a pas vue récemment : on la cherche d'abord. */
    private BluetoothDevice find(final Request r) throws InterruptedException {
        final Object lock = new Object();
        final BluetoothDevice[] found = new BluetoothDevice[1];
        final boolean[] stop = new boolean[1];
        final PrinterFinder finder = new PrinterFinder(adapter);
        finder.start(new PrinterFinder.Listener() {
            @Override public void onDevice(BluetoothDevice device, String name) {
                if (!device.getAddress().equals(r.address)) return;
                synchronized (lock) {
                    found[0] = device;
                    lock.notifyAll();
                }
            }
            @Override public void onScanFailed() {
                synchronized (lock) {
                    stop[0] = true;
                    lock.notifyAll();
                }
            }
        });
        try {
            long end = System.nanoTime() / 1000000L + SCAN_MS;
            synchronized (lock) {
                while (found[0] == null && !stop[0]) {
                    long left = end - System.nanoTime() / 1000000L;
                    if (left <= 0) break;
                    lock.wait(left);
                }
            }
        } finally {
            finder.stop();
        }
        return found[0];
    }
}
