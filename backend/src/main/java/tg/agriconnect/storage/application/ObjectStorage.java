package tg.agriconnect.storage.application;

import java.net.URI;
import java.time.Duration;
import java.util.Optional;

/** Port du stockage d'objets (S3 compatible : SeaweedFS en dev, fournisseur S3 en prod). */
public interface ObjectStorage {

    /** Qualificatif du bucket des pièces d'identité (ADR 0012). */
    String PRIVATE = "private-storage";

    /** URL d'envoi direct par le client ({@code PUT}), signée avec le type et la taille déclarés. */
    URI presignPut(String key, String contentType, long contentLength, Duration ttl);

    /** URL de lecture de courte durée. */
    URI presignGet(String key, Duration ttl);

    /**
     * URL de lecture de courte durée d'un document sensible : la réponse demande au navigateur de
     * ne rien garder en cache ({@code Cache-Control: no-store}).
     */
    URI presignGetNoStore(String key, Duration ttl);

    /** Contenu de l'objet, au plus {@code maxBytes + 1} octets ; vide si l'objet n'existe pas. */
    Optional<byte[]> read(String key, long maxBytes);

    void write(String key, byte[] content, String contentType);

    void delete(String key);
}
