package org.bizen.aiprint.printer;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Famille Phomemo M02 : commandes ESC/POS, image par bandes « GS v 0 ».
 *
 * Protocole reconstitué par la communauté (vivier/phomemo-tools, theacodes/phomemo_m02s) ;
 * réponses de la M02 Pro vérifiées par s04/phomemo (PROTOCOL.md).
 */
public final class PhomemoM02Driver implements PrinterDriver {
    static final String M02_PRO = "m02pro";
    static final String M02S = "m02s";

    private static final UUID WRITE = UUID.fromString("0000ff02-0000-1000-8000-00805f9b34fb");
    private static final UUID NOTIFY = UUID.fromString("0000ff03-0000-1000-8000-00805f9b34fb");
    private static final int MAX_ROWS = 255;

    /**
     * Micrologiciel, batterie, papier, capot, température.
     * NE JAMAIS envoyer 1F 11 NN avec NN > 0x14 : cela a rendu une M02X inutilisable.
     */
    private static final int[] QUERIES = {0x07, 0x08, 0x11, 0x12, 0x13};

    @Override public UUID writeCharacteristic() { return WRITE; }
    @Override public UUID notifyCharacteristic() { return NOTIFY; }

    /** L'imprimante annonce 182 octets au plus. */
    @Override public int maxPacketSize() { return 180; }

    /** Au-delà d'environ 10 Ko/s, des lignes peuvent manquer en fin de ticket. */
    @Override public int packetIntervalMs() { return 25; }

    @Override
    public List<byte[]> encode(PrinterModel model, MonoImage image, int feedLines) {
        if (image.width != model.widthDots)
            throw new IllegalArgumentException("largeur " + image.width + " au lieu de " + model.widthDots);
        List<byte[]> out = new ArrayList<>();
        ByteArrayOutputStream init = new ByteArrayOutputStream();
        put(init, 0x1B, 0x40);                                    // initialiser
        if (model.dpi == 300) put(init, 0x1F, 0x11, 0x02, 0x04);  // réglage de chauffe des modèles 300 dpi
        put(init, 0x1B, 0x61, 0x01);                              // centrer
        out.add(init.toByteArray());
        for (int top = 0; top < image.height; top += MAX_ROWS) {
            int rows = Math.min(MAX_ROWS, image.height - top);
            byte[] block = new byte[8 + rows * image.stride];
            block[0] = 0x1D;
            block[1] = 0x76;
            block[2] = 0x30;
            block[4] = (byte) image.stride;
            block[5] = (byte) (image.stride >> 8);
            block[6] = (byte) rows;
            System.arraycopy(image.data, top * image.stride, block, 8, rows * image.stride);
            // Certains micrologiciels prennent 0x0A pour un saut de ligne, même dans l'image :
            // on décale ces deux points d'un cran, ce qui ne se voit pas.
            for (int i = 8; i < block.length; i++) if (block[i] == 0x0A) block[i] = 0x14;
            out.add(block);
        }
        out.add(feed(feedLines));
        return out;
    }

    @Override public byte[] afterCancel() { return feed(6); }

    @Override
    public List<byte[]> statusQueries(PrinterModel model) {
        if (!M02_PRO.equals(model.id)) return Collections.emptyList();
        List<byte[]> out = new ArrayList<>();
        for (int q : QUERIES) out.add(new byte[]{0x1F, 0x11, (byte) q});
        return out;
    }

    @Override
    public void parse(byte[] d, PrinterStatus s) {
        // Plusieurs réponses peuvent arriver collées, surtout en Bluetooth classique.
        for (int i = 0; i + 1 < d.length; i++) {
            if (d[i] == 0x01) {
                s.acknowledgedPackets += d[i + 1] & 0xFF;
                i++;
                continue;
            }
            if (i + 2 >= d.length) break;
            if (d[i] == 0x02) { // taille de paquet annoncée
                i += 2;
                continue;
            }
            if (d[i] != 0x1A) continue;
            int kind = d[i + 1] & 0xFF;
            int v = d[i + 2] & 0xFF;
            switch (kind) {
                case 0x0F:
                    if (v == 0x0C) s.completedJobs++;
                    break;
                case 0x04:
                    if (v <= 100) s.batteryPercent = v; // au-delà : sens inconnu, sans doute la charge
                    break;
                case 0x06:
                    if (v == 0x89) s.paperPresent = true;
                    else if (v == 0x88) s.paperPresent = false;
                    break;
                case 0x05:
                    if (v == 0x98) s.coverClosed = true;
                    else if (v == 0x99) s.coverClosed = false;
                    break;
                case 0x03:
                    if (v == 0xA8) s.tooHot = false;
                    else if (v == 0xA9) s.tooHot = true;
                    break;
                case 0x07:
                    if (i + 4 < d.length) {
                        s.firmware = v + "." + (d[i + 3] & 0xFF) + "." + (d[i + 4] & 0xFF);
                        i += 2;
                    }
                    break;
                default:
                    continue;
            }
            i += 2;
        }
    }

    private static byte[] feed(int lines) {
        return new byte[]{0x1B, 0x64, (byte) Math.max(0, Math.min(255, lines))};
    }

    private static void put(ByteArrayOutputStream o, int... bytes) {
        for (int b : bytes) o.write(b);
    }
}
