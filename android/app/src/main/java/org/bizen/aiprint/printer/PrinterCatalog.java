package org.bizen.aiprint.printer;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Toutes les imprimantes connues. Un nouveau modèle s'ajoute ici. */
public final class PrinterCatalog {
    private static final PrinterDriver M02 = new PhomemoM02Driver();

    public static final List<PrinterModel> MODELS = Collections.unmodifiableList(Arrays.asList(
            new PrinterModel(PhomemoM02Driver.M02_PRO, "Phomemo M02 Pro", 576, 300, "M02PRO", true, M02),
            new PrinterModel(PhomemoM02Driver.M02S, "Phomemo M02S", 576, 300, "M02S", false, M02),
            new PrinterModel("m02", "Phomemo M02", 384, 203, "M02", false, M02),
            new PrinterModel("t02", "Phomemo T02", 384, 203, "T02", false, M02)));

    private PrinterCatalog() {}

    public static PrinterModel defaultModel() {
        return MODELS.get(0);
    }

    public static PrinterModel byId(String id) {
        for (PrinterModel m : MODELS) if (m.id.equals(id)) return m;
        return null;
    }

    /** Reconnaît un modèle à son nom Bluetooth, ou rend null. */
    public static PrinterModel byBluetoothName(String name) {
        if (name == null) return null;
        String key = name.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
        PrinterModel best = null;
        for (PrinterModel m : MODELS)
            if (key.endsWith(m.bluetoothName)
                    && (best == null || m.bluetoothName.length() > best.bluetoothName.length())) best = m;
        return best;
    }
}
