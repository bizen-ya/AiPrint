package org.bizen.aiprint.ble;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;

/** Derniers évènements techniques, gardés en mémoire pour l'écran de diagnostic. */
public final class Journal {
    private static final int MAX = 250;
    private static final ArrayDeque<String> LINES = new ArrayDeque<>();

    private Journal() {}

    public static synchronized void add(String line) {
        LINES.add(new SimpleDateFormat("HH:mm:ss.SSS", Locale.ROOT).format(new Date()) + " " + line);
        while (LINES.size() > MAX) LINES.poll();
    }

    public static synchronized String text() {
        StringBuilder b = new StringBuilder();
        for (String l : LINES) b.append(l).append('\n');
        return b.toString();
    }

    static String hex(byte[] d) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < Math.min(24, d.length); i++) b.append(String.format(Locale.ROOT, "%02X ", d[i]));
        return b.append(d.length > 24 ? "… (" + d.length + ")" : "").toString().trim();
    }
}
