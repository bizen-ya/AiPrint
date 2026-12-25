package org.bizen.aiprint.ble;

/** Échec d'impression, avec le message (ressource texte) à montrer. */
public final class PrintException extends Exception {
    public final int messageRes;
    /** L'imprimante signale un problème, mais on peut essayer quand même. */
    public final boolean canForce;

    public PrintException(int messageRes) { this(messageRes, false); }

    public PrintException(int messageRes, boolean canForce) {
        super("print error");
        this.messageRes = messageRes;
        this.canForce = canForce;
    }
}
