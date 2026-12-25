package org.bizen.aiprint.printer;

/** Un modèle précis : dimensions, nom Bluetooth et langage. */
public final class PrinterModel {
    public final String id;
    public final String label;
    public final int widthDots;
    public final int dpi;
    /** Nom Bluetooth attendu, en majuscules et sans espace ni tiret. */
    final String bluetoothName;
    /** L'imprimante signale la fin de chaque ticket. */
    public final boolean reportsCompletion;
    public final PrinterDriver driver;

    PrinterModel(String id, String label, int widthDots, int dpi, String bluetoothName,
                 boolean reportsCompletion, PrinterDriver driver) {
        if (widthDots % 8 != 0) throw new IllegalArgumentException("largeur multiple de 8 attendue");
        this.id = id;
        this.label = label;
        this.widthDots = widthDots;
        this.dpi = dpi;
        this.bluetoothName = bluetoothName;
        this.reportsCompletion = reportsCompletion;
        this.driver = driver;
    }

    public float dotsToCm(int dots) {
        return dots * 2.54f / dpi;
    }
}
