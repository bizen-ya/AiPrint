package org.bizen.aiprint.ble;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.BluetoothStatusCodes;
import android.content.Context;
import android.os.Build;
import android.os.SystemClock;
import java.util.UUID;
import org.bizen.aiprint.R;
import org.bizen.aiprint.printer.PrinterDriver;

/** Liaison Bluetooth LE. À utiliser hors du fil principal : tout y est bloquant. */
@SuppressLint("MissingPermission")
public final class BleLink implements PrinterLink {
    private static final UUID CCCD = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");

    private final Object lock = new Object();
    private final Receiver receiver;
    private BluetoothGatt gatt;
    private BluetoothGattCharacteristic writeChar;
    private int mtu = 23;
    private boolean connected;
    private boolean closed;
    private static final int CONNECT = 1, MTU = 2, SERVICES = 3, DESCRIPTOR = 4, WRITE = 5;

    /** Opération attendue : la réponse tardive d'une autre opération ne doit pas la terminer. */
    private int op;
    private boolean opDone;
    private boolean opOk;

    private BleLink(Receiver receiver) { this.receiver = receiver; }

    public static BleLink open(Context context, BluetoothDevice device, PrinterDriver driver,
                               Receiver receiver) throws PrintException, InterruptedException {
        // La première connexion échoue parfois sans raison sur Android : on en tente trois.
        for (int attempt = 0; ; attempt++) {
            BleLink link = new BleLink(receiver);
            try {
                link.connect(context, device, driver);
                return link;
            } catch (PrintException e) {
                link.close();
                if (attempt == 2 || e.messageRes != R.string.err_connect) throw e;
                Thread.sleep(600);
            } catch (InterruptedException | RuntimeException e) {
                link.close();
                throw e;
            }
        }
    }

    private void connect(Context context, BluetoothDevice device, PrinterDriver driver)
            throws PrintException, InterruptedException {
        begin(CONNECT);
        gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE);
        if (gatt == null || !await(10000)) throw new PrintException(R.string.err_connect);

        gatt.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH);
        begin(MTU);
        if (gatt.requestMtu(247)) await(3000); // sans réponse, on garde les petits paquets

        begin(SERVICES);
        if (!gatt.discoverServices() || !await(10000)) throw new PrintException(R.string.err_connect);
        for (BluetoothGattService s : gatt.getServices()) {
            StringBuilder line = new StringBuilder("LE : service ").append(s.getUuid().toString(), 4, 8).append(" :");
            for (BluetoothGattCharacteristic c : s.getCharacteristics())
                line.append(' ').append(c.getUuid().toString(), 4, 8).append('/').append(c.getProperties());
            Journal.add(line.toString());
        }
        writeChar = find(driver.writeCharacteristic());
        if (writeChar == null) throw new PrintException(R.string.err_not_a_printer);

        BluetoothGattCharacteristic notify =
                driver.notifyCharacteristic() == null ? null : find(driver.notifyCharacteristic());
        if (notify != null && gatt.setCharacteristicNotification(notify, true)) {
            BluetoothGattDescriptor d = notify.getDescriptor(CCCD);
            if (d != null) {
                begin(DESCRIPTOR);
                Journal.add("LE : réponses activées : " + (writeDescriptor(d) && await(3000)));
            }
        }
    }

    private BluetoothGattCharacteristic find(UUID uuid) {
        for (BluetoothGattService s : gatt.getServices()) {
            BluetoothGattCharacteristic c = s.getCharacteristic(uuid);
            if (c != null) return c;
        }
        return null;
    }

    @SuppressWarnings("deprecation")
    private boolean writeDescriptor(BluetoothGattDescriptor d) {
        byte[] on = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE;
        if (Build.VERSION.SDK_INT >= 33)
            return gatt.writeDescriptor(d, on) == BluetoothStatusCodes.SUCCESS;
        d.setValue(on);
        return gatt.writeDescriptor(d);
    }

    @Override public boolean paced() { return false; }

    @Override public int maxPayload() {
        synchronized (lock) { return mtu - 3; }
    }

    @Override
    public void send(byte[] packet) throws PrintException, InterruptedException {
        long deadline = SystemClock.elapsedRealtime() + 8000;
        while (true) {
            synchronized (lock) {
                if (!connected) throw new PrintException(R.string.err_disconnected);
            }
            begin(WRITE);
            if (write(packet)) break;
            if (SystemClock.elapsedRealtime() > deadline) throw new PrintException(R.string.err_disconnected);
            Thread.sleep(10); // file d'attente du téléphone pleine
        }
        if (!await(8000)) throw new PrintException(R.string.err_disconnected);
    }

    @SuppressWarnings("deprecation")
    private boolean write(byte[] packet) {
        // La M02 Pro ignore les écritures « avec réponse ».
        int type = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE;
        if (Build.VERSION.SDK_INT >= 33)
            return gatt.writeCharacteristic(writeChar, packet, type) == BluetoothStatusCodes.SUCCESS;
        writeChar.setWriteType(type);
        writeChar.setValue(packet);
        return gatt.writeCharacteristic(writeChar);
    }

    private void begin(int kind) {
        synchronized (lock) {
            op = kind;
            opDone = false;
            opOk = false;
        }
    }

    private boolean await(long ms) throws InterruptedException {
        long end = SystemClock.elapsedRealtime() + ms;
        synchronized (lock) {
            while (!opDone) {
                long left = end - SystemClock.elapsedRealtime();
                if (left <= 0) return false;
                lock.wait(left);
            }
            return opOk;
        }
    }

    private void finish(int kind, boolean ok) {
        synchronized (lock) {
            if (kind != op && kind != CONNECT) return;
            opDone = true;
            opOk = ok;
            lock.notifyAll();
        }
    }

    @Override
    public void close() {
        synchronized (lock) {
            closed = true;
            connected = false;
        }
        if (gatt != null) {
            gatt.disconnect();
            gatt.close();
        }
    }

    private final BluetoothGattCallback callback = new BluetoothGattCallback() {
        @Override public void onConnectionStateChange(BluetoothGatt g, int status, int state) {
            Journal.add("LE : connexion, état " + state + ", code " + status);
            boolean up = status == BluetoothGatt.GATT_SUCCESS && state == BluetoothProfile.STATE_CONNECTED;
            boolean lost;
            synchronized (lock) {
                lost = connected && !up && !closed;
                connected = up;
            }
            finish(CONNECT, up);
            if (lost) receiver.onDisconnected();
        }
        @Override public void onMtuChanged(BluetoothGatt g, int value, int status) {
            Journal.add("LE : paquets de " + value + ", code " + status);
            if (status == BluetoothGatt.GATT_SUCCESS) synchronized (lock) { mtu = value; }
            finish(MTU, status == BluetoothGatt.GATT_SUCCESS);
        }
        @Override public void onServicesDiscovered(BluetoothGatt g, int status) {
            finish(SERVICES, status == BluetoothGatt.GATT_SUCCESS);
        }
        @Override public void onDescriptorWrite(BluetoothGatt g, BluetoothGattDescriptor d, int status) {
            finish(DESCRIPTOR, status == BluetoothGatt.GATT_SUCCESS);
        }
        @Override public void onCharacteristicWrite(BluetoothGatt g, BluetoothGattCharacteristic c, int status) {
            finish(WRITE, status == BluetoothGatt.GATT_SUCCESS);
        }
        @Override public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c, byte[] value) {
            receiver.onData(value);
        }
        @SuppressWarnings("deprecation")
        @Override public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c) {
            if (Build.VERSION.SDK_INT < 33 && c.getValue() != null) receiver.onData(c.getValue().clone());
        }
    };
}
