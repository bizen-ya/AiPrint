package org.bizen.aiprint.printer;

import java.util.List;
import java.util.UUID;

/**
 * Le langage d'une famille d'imprimantes. Pour prendre en charge une nouvelle famille :
 * écrire une classe qui implémente cette interface, puis ajouter ses modèles à
 * {@link PrinterCatalog}. Le reste de l'application n'a pas à changer.
 */
public interface PrinterDriver {
    /** Caractéristique Bluetooth LE qui reçoit les données. */
    UUID writeCharacteristic();

    /** Caractéristique qui envoie les réponses, ou null si la famille n'en a pas. */
    UUID notifyCharacteristic();

    /** Taille maximale d'un paquet Bluetooth. */
    int maxPacketSize();

    /** Pause entre deux paquets, en millisecondes. */
    int packetIntervalMs();

    /**
     * Un ticket complet, en segments. L'envoi ne peut être annulé qu'entre deux segments,
     * chacun doit donc laisser l'imprimante dans un état propre.
     */
    List<byte[]> encode(PrinterModel model, MonoImage image, int feedLines);

    /** Commande envoyée après une annulation, pour sortir le papier déjà imprimé. */
    byte[] afterCancel();

    /** Questions d'état sans effet sur l'impression. Liste vide si aucune n'est connue. */
    List<byte[]> statusQueries(PrinterModel model);

    /** Range une réponse de l'imprimante dans {@code status}. */
    void parse(byte[] notification, PrinterStatus status);
}
