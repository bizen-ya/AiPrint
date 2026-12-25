package org.bizen.aiprint.ble;

import java.util.List;
import org.bizen.aiprint.R;
import org.bizen.aiprint.printer.MonoImage;
import org.bizen.aiprint.printer.PrinterModel;
import org.bizen.aiprint.printer.PrinterStatus;

/** Déroulé d'une impression : état, envoi régulé, attente de la fin réelle. */
public final class PrintJob implements PrinterLink.Receiver {
    public interface Progress {
        void onProgress(int percent);
    }

    /** Résultat : FINISHED_UNCONFIRMED si l'imprimante n'a pas signalé la fin. */
    public enum Result { FINISHED, FINISHED_UNCONFIRMED, CANCELLED }

    /** Paquets en vol au plus, quand l'imprimante les acquitte. */
    private static final int WINDOW = 8;

    private final PrinterModel model;
    private final int extraDelayMs;
    private final PrinterStatus status = new PrinterStatus();
    private boolean lost;
    private volatile boolean cancelled;
    private int sentPackets;
    private int received;

    public PrintJob(PrinterModel model, int extraDelayMs) {
        this.model = model;
        this.extraDelayMs = extraDelayMs;
    }

    public PrinterStatus status() { return status; }

    public void cancel() { cancelled = true; }

    @Override public synchronized void onData(byte[] data) {
        if (received++ < 60) Journal.add("reçu " + Journal.hex(data));
        model.driver.parse(data, status);
        notifyAll();
    }

    @Override public synchronized void onDisconnected() {
        lost = true;
        notifyAll();
    }

    /** Demande l'état ; n'échoue pas si l'imprimante ne répond pas. */
    public void queryStatus(PrinterLink link) throws PrintException, InterruptedException {
        for (byte[] q : model.driver.statusQueries(model)) {
            write(link, q);
            Thread.sleep(150);
        }
        synchronized (this) {
            long end = now() + 800;
            while (status.paperPresent == null && !lost && now() < end
                    && !model.driver.statusQueries(model).isEmpty()) wait(Math.max(1, end - now()));
        }
    }

    public synchronized void requireReady() throws PrintException {
        if (Boolean.FALSE.equals(status.coverClosed)) throw new PrintException(R.string.err_cover, true);
        if (Boolean.FALSE.equals(status.paperPresent)) throw new PrintException(R.string.err_paper, true);
        if (Boolean.TRUE.equals(status.tooHot)) throw new PrintException(R.string.err_hot, true);
    }

    public Result print(PrinterLink link, MonoImage image, int copies, int feedLines, Progress progress)
            throws PrintException, InterruptedException {
        List<byte[]> segments = model.driver.encode(model, image, feedLines);
        long total = 0;
        for (byte[] s : segments) total += s.length;
        total *= copies;
        long sent = 0;
        int before;
        synchronized (this) { before = status.completedJobs; }
        boolean confirmed = true;
        for (int copy = 1; copy <= copies; copy++) {
            for (byte[] segment : segments) {
                if (cancelled) {
                    if (sent > 0) {
                        write(link, model.driver.afterCancel());
                        Thread.sleep(1500);
                    }
                    return Result.CANCELLED;
                }
                write(link, segment);
                sent += segment.length;
                progress.onProgress((int) (sent * 100 / total));
            }
            // Couper la liaison trop tôt fait perdre le bas du ticket.
            Journal.add("tout est envoyé : " + sentPackets + " paquets, " + status.acknowledgedPackets + " acquittés");
            confirmed &= waitForEnd(before + copy, image.height);
            Journal.add("fin signalée par l'imprimante : " + confirmed);
        }
        return confirmed ? Result.FINISHED : Result.FINISHED_UNCONFIRMED;
    }

    private boolean waitForEnd(int jobs, int rows) throws PrintException, InterruptedException {
        if (!model.reportsCompletion) {
            Thread.sleep(2000 + rows * 4L);
            return true;
        }
        long end = now() + 8000 + rows * 25L;
        synchronized (this) {
            while (status.completedJobs < jobs) {
                if (lost) throw new PrintException(R.string.err_disconnected);
                long left = end - now();
                if (left <= 0) return false;
                wait(left);
            }
        }
        return true;
    }

    private void write(PrinterLink link, byte[] data) throws PrintException, InterruptedException {
        int size = link.paced() ? link.maxPayload()
                : Math.max(20, Math.min(model.driver.maxPacketSize(), link.maxPayload()));
        for (int i = 0; i < data.length; i += size) {
            if (!link.paced()) waitForRoom();
            byte[] packet = new byte[Math.min(size, data.length - i)];
            System.arraycopy(data, i, packet, 0, packet.length);
            link.send(packet);
            sentPackets++;
            Thread.sleep((link.paced() ? 0 : model.driver.packetIntervalMs()) + extraDelayMs);
        }
    }

    /** Si l'imprimante acquitte les paquets, ne pas prendre trop d'avance sur elle. */
    private synchronized void waitForRoom() throws PrintException, InterruptedException {
        long end = now() + 3000;
        while (!lost && status.acknowledgedPackets > 0
                && sentPackets - status.acknowledgedPackets >= WINDOW) {
            long left = end - now();
            if (left <= 0) {
                sentPackets = status.acknowledgedPackets; // acquittements perdus : on repart de zéro
                break;
            }
            wait(left);
        }
        if (lost) throw new PrintException(R.string.err_disconnected);
    }

    private static long now() { return System.nanoTime() / 1000000L; }
}
