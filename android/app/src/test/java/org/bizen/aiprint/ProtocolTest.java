package org.bizen.aiprint;

import static org.junit.Assert.*;

import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Random;
import org.bizen.aiprint.ble.PrintException;
import org.bizen.aiprint.ble.PrintJob;
import org.bizen.aiprint.ble.PrinterLink;
import org.bizen.aiprint.printer.*;
import org.junit.Test;

public class ProtocolTest {
    private final PrinterModel pro = PrinterCatalog.byId("m02pro");

    /** Imprimante simulée : relit le flux reçu et reconstitue l'image. Refuse tout octet imprévu. */
    static class FakePrinter implements PrinterLink {
        final PrintJob job;
        final ByteArrayOutputStream in = new ByteArrayOutputStream();
        final java.util.List<byte[]> pages = new java.util.ArrayList<>();
        int payload = 244, maxPacket, unacked, maxUnacked, paper = 0x89, cutAfter = -1, packets;
        boolean silent;
        FakePrinter(PrintJob job) { this.job = job; }
        boolean paced;
        @Override public boolean paced() { return paced; }
        @Override public int maxPayload() { return payload; }
        @Override public void send(byte[] p) throws PrintException {
            maxPacket = Math.max(maxPacket, p.length);
            if (++packets == cutAfter) { job.onDisconnected(); throw new PrintException(R.string.err_disconnected); }
            in.write(p, 0, p.length);
            if (p.length == 3 && p[0] == 0x1F && p[1] == 0x11) {
                assertTrue("commande dangereuse", p[2] <= 0x14);
                in.reset();
                if (p[2] == 0x11) job.onData(new byte[]{0x1A, 0x06, (byte) paper});
                if (p[2] == 0x08) job.onData(new byte[]{0x1A, 0x04, 47});
                if (p[2] == 0x07) job.onData(new byte[]{0x1A, 0x07, 2, 0, 6});
            }
            if (!silent) job.onData(new byte[]{1, 1});
            byte[] all = in.toByteArray();
            byte[] page = decode(all);
            if (page != null) {
                pages.add(page);
                in.reset();
                if (!silent) job.onData(new byte[]{0x1A, 0x0F, 0x0C});
            }
        }
        @Override public void close() {}

        /** Rend l'image si le ticket est complet, null s'il manque des octets. */
        static byte[] decode(byte[] d) {
            int i = 0;
            ByteArrayOutputStream img = new ByteArrayOutputStream();
            while (i < d.length) {
                if (d.length - i < 3) return null;
                if (d[i] == 0x1B && d[i + 1] == 0x40) i += 2;
                else if (d[i] == 0x1B && d[i + 1] == 0x61) i += 3;
                else if (d[i] == 0x1F) { if (d.length - i < 4) return null; assertEquals(0x02, d[i + 2]); i += 4; }
                else if (d[i] == 0x1D) {
                    if (d.length - i < 8) return null;
                    assertEquals(0x76, d[i + 1]); assertEquals(0x30, d[i + 2]); assertEquals(0, d[i + 3]);
                    int w = (d[i + 4] & 255) | (d[i + 5] & 255) << 8, h = (d[i + 6] & 255) | (d[i + 7] & 255) << 8;
                    assertEquals(72, w); assertTrue(h > 0 && h <= 255);
                    if (d.length - i < 8 + w * h) return null;
                    img.write(d, i + 8, w * h);
                    i += 8 + w * h;
                } else if (d[i] == 0x1B && d[i + 1] == 0x64) return img.toByteArray();
                else fail("octet imprévu " + d[i] + " à " + i);
            }
            return null;
        }
    }

    private MonoImage noise(int h) {
        MonoImage m = new MonoImage(576, h);
        new Random(1).nextBytes(m.data);
        for (int i = 0; i < m.data.length; i++) if (m.data[i] == 0x0A) m.data[i] = 0;
        return m;
    }

    private static final PrintJob.Progress NONE = new PrintJob.Progress() { @Override public void onProgress(int p) {} };

    @Test public void bytesMatchDocumentedProtocol() {
        MonoImage m = new MonoImage(576, 300);
        m.set(0, 0);
        m.set(575, 299);
        List<byte[]> s = pro.driver.encode(pro, m, 4);
        assertEquals(4, s.size());
        assertArrayEquals(new byte[]{0x1B, 0x40, 0x1F, 0x11, 0x02, 0x04, 0x1B, 0x61, 0x01}, s.get(0));
        assertArrayEquals(new byte[]{0x1D, 0x76, 0x30, 0, 72, 0, (byte) 255, 0, (byte) 0x80}, java.util.Arrays.copyOf(s.get(1), 9));
        assertEquals(8 + 255 * 72, s.get(1).length);
        assertEquals(8 + 45 * 72, s.get(2).length);
        assertEquals(1, s.get(2)[s.get(2).length - 1]);
        assertArrayEquals(new byte[]{0x1B, 0x64, 4}, s.get(3));
    }

    @Test public void wholeTicketArrivesIntact() throws Exception {
        PrintJob job = new PrintJob(pro, 0);
        FakePrinter p = new FakePrinter(job);
        job.queryStatus(p);
        job.requireReady();
        assertEquals(47, (int) job.status().batteryPercent);
        assertEquals("2.0.6", job.status().firmware);
        MonoImage m = noise(300);
        assertEquals(PrintJob.Result.FINISHED, job.print(p, m, 2, 4, NONE));
        assertEquals(2, p.pages.size());
        assertArrayEquals(m.data, p.pages.get(0));
        assertArrayEquals(m.data, p.pages.get(1));
        assertTrue(p.maxPacket <= 180);
    }

    @Test public void classicBluetoothStream() throws Exception {
        PrintJob job = new PrintJob(pro, 0);
        FakePrinter p = new FakePrinter(job);
        p.paced = true;
        p.payload = 512;
        MonoImage m = noise(300);
        assertEquals(PrintJob.Result.FINISHED, job.print(p, m, 1, 4, NONE));
        assertArrayEquals(m.data, p.pages.get(0));
        PrinterStatus s = new PrinterStatus();
        pro.driver.parse(new byte[]{1, 1, 2, (byte) 0xB6, 0, 0x1A, 4, 47, 0x1A, 0x0F, 0x0C, 1, 3}, s);
        assertEquals(4, s.acknowledgedPackets);
        assertEquals(47, (int) s.batteryPercent);
        assertEquals(1, s.completedJobs);
    }

    @Test public void smallPacketsWhenNegotiationFails() throws Exception {
        PrintJob job = new PrintJob(pro, 0);
        FakePrinter p = new FakePrinter(job);
        p.payload = 20;
        MonoImage m = noise(20);
        assertEquals(PrintJob.Result.FINISHED, job.print(p, m, 1, 4, NONE));
        assertArrayEquals(m.data, p.pages.get(0));
        assertEquals(20, p.maxPacket);
    }

    @Test public void silentPrinterIsReportedUnconfirmed() throws Exception {
        PrintJob job = new PrintJob(pro, 0);
        FakePrinter p = new FakePrinter(job);
        p.silent = true;
        assertEquals(PrintJob.Result.FINISHED_UNCONFIRMED, job.print(p, noise(10), 1, 4, NONE));
        assertEquals(1, p.pages.size());
    }

    @Test public void paperOutStopsBeforePrinting() throws Exception {
        PrintJob job = new PrintJob(pro, 0);
        FakePrinter p = new FakePrinter(job);
        p.paper = 0x88;
        job.queryStatus(p);
        try { job.requireReady(); fail(); } catch (PrintException e) {
            assertEquals(R.string.err_paper, e.messageRes);
            assertTrue(e.canForce);
        }
    }

    @Test public void lostLinkFails() throws Exception {
        PrintJob job = new PrintJob(pro, 0);
        FakePrinter p = new FakePrinter(job);
        p.cutAfter = 5;
        try { job.print(p, noise(50), 1, 4, NONE); fail(); } catch (PrintException e) {
            assertEquals(R.string.err_disconnected, e.messageRes);
        }
    }

    @Test public void cancelStopsBetweenBlocks() throws Exception {
        final PrintJob job = new PrintJob(pro, 0);
        FakePrinter p = new FakePrinter(job);
        PrintJob.Result r = job.print(p, noise(900), 1, 4, new PrintJob.Progress() {
            @Override public void onProgress(int percent) { if (percent > 20) job.cancel(); }
        });
        assertEquals(PrintJob.Result.CANCELLED, r);
        assertEquals(255 * 72, p.pages.get(0).length); // une bande entière, puis l'avance du papier
    }

    @Test public void bluetoothNames() {
        assertEquals("m02pro", PrinterCatalog.byBluetoothName("M02 Pro").id);
        assertEquals("m02pro", PrinterCatalog.byBluetoothName("Mr.in_M02 Pro").id);
        assertEquals("m02s", PrinterCatalog.byBluetoothName("M02S").id);
        assertEquals("m02", PrinterCatalog.byBluetoothName("Mr.in_M02").id);
        assertNull(PrinterCatalog.byBluetoothName("M02X"));
        assertNull(PrinterCatalog.byBluetoothName(null));
    }

    @Test public void photoKeepsAverageDarkness() {
        int[] g = new int[200 * 200];
        java.util.Arrays.fill(g, 102); // 60 % de noir
        MonoImage m = Dither.photo(g, 200, 200);
        int n = 0;
        for (int y = 0; y < 200; y++) for (int x = 0; x < 200; x++) if (m.get(x, y)) n++;
        assertEquals(0.6, n / 40000.0, 0.01);
    }
}
