package tg.agriconnect.storage.domain;

public enum MediaStatus {
    /** URL d'envoi délivrée ; fichier pas encore vérifié. */
    PENDING,
    /** Fichier vérifié et réencodé ; utilisable dans une annonce. */
    READY
}
