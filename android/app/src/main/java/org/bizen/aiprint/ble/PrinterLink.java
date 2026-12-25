package org.bizen.aiprint.ble;

/** Liaison ouverte avec une imprimante. Séparée du Bluetooth pour pouvoir tester PrintJob. */
public interface PrinterLink {
    interface Receiver {
        void onData(byte[] data);
        void onDisconnected();
    }

    /** Charge utile maximale négociée. */
    int maxPayload();

    /** Envoie un paquet ; bloque jusqu'à ce que le téléphone l'ait pris en charge. */
    void send(byte[] packet) throws PrintException, InterruptedException;

    /** Vrai si la liaison régule elle-même le débit : pas de pause ni de comptage à ajouter. */
    boolean paced();

    void close();
}
