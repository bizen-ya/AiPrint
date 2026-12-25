package org.bizen.aiprint.printer;

/** Ce que l'imprimante a dit d'elle-même. null = pas (encore) de réponse. */
public final class PrinterStatus {
    public Integer batteryPercent;
    public Boolean paperPresent;
    public Boolean coverClosed;
    public Boolean tooHot;
    public String firmware;

    /** Paquets acquittés et tickets terminés depuis la connexion. */
    public int acknowledgedPackets;
    public int completedJobs;
}
