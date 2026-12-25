package org.bizen.aiprint.ble;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.UUID;
import org.bizen.aiprint.R;

/**
 * Liaison Bluetooth classique (port série), pour une imprimante associée dans les réglages du
 * téléphone : dans cet état, elle peut ne plus s'annoncer en Bluetooth LE.
 */
@SuppressLint("MissingPermission")
public final class SppLink implements PrinterLink {
    private static final UUID SERIAL_PORT = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb");

    private final BluetoothSocket socket;
    private volatile boolean closed;

    private SppLink(BluetoothSocket socket) { this.socket = socket; }

    public static SppLink open(BluetoothDevice device, final Receiver receiver) throws PrintException {
        for (int attempt = 0; attempt < 2; attempt++) {
            boolean secure = attempt == 0;
            BluetoothSocket socket = null;
            try {
                socket = secure ? device.createRfcommSocketToServiceRecord(SERIAL_PORT)
                        : device.createInsecureRfcommSocketToServiceRecord(SERIAL_PORT);
                socket.connect();
                Journal.add("classique : connecté" + (secure ? "" : " (non sécurisé)"));
                final SppLink link = new SppLink(socket);
                new Thread("lecture") {
                    @Override public void run() { link.read(receiver); }
                }.start();
                return link;
            } catch (IOException e) {
                Journal.add("classique : échec " + (secure ? "sécurisé" : "non sécurisé") + " : " + e.getMessage());
                closeQuietly(socket);
            }
        }
        throw new PrintException(R.string.err_connect);
    }

    private void read(Receiver receiver) {
        byte[] buffer = new byte[256];
        try {
            InputStream in = socket.getInputStream();
            int n;
            while ((n = in.read(buffer)) >= 0) receiver.onData(Arrays.copyOf(buffer, n));
        } catch (IOException e) {
            if (!closed) Journal.add("classique : lecture interrompue : " + e.getMessage());
        }
        if (!closed) receiver.onDisconnected();
    }

    @Override public int maxPayload() { return 512; }

    /** Le port série ralentit lui-même l'envoi quand l'imprimante est pleine. */
    @Override public boolean paced() { return true; }

    @Override public void send(byte[] packet) throws PrintException {
        try {
            socket.getOutputStream().write(packet);
        } catch (IOException e) {
            Journal.add("classique : envoi impossible : " + e.getMessage());
            throw new PrintException(R.string.err_disconnected);
        }
    }

    @Override public void close() {
        closed = true;
        closeQuietly(socket);
    }

    private static void closeQuietly(BluetoothSocket s) {
        try {
            if (s != null) s.close();
        } catch (IOException ignored) {
            // déjà fermé
        }
    }
}
