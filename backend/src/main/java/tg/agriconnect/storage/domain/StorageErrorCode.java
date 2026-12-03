package tg.agriconnect.storage.domain;

import org.springframework.http.HttpStatus;
import tg.agriconnect.common.error.ErrorCode;

/** Codes d'erreur du module storage. */
public enum StorageErrorCode implements ErrorCode {
    MEDIA_NOT_FOUND(HttpStatus.NOT_FOUND),
    /** Type déclaré ou réel autre que JPEG ou PNG. */
    MEDIA_TYPE_NOT_ALLOWED(HttpStatus.BAD_REQUEST),
    /** Fichier de plus de 8 Mo. */
    MEDIA_TOO_LARGE(HttpStatus.BAD_REQUEST),
    /** Confirmation demandée alors que le fichier n'a pas été envoyé (ou a expiré). */
    MEDIA_NOT_UPLOADED(HttpStatus.CONFLICT),
    /** Fichier illisible, corrompu ou de dimensions démesurées. */
    MEDIA_INVALID_IMAGE(HttpStatus.BAD_REQUEST),
    /** Média pas encore confirmé, utilisé dans une annonce. */
    MEDIA_NOT_READY(HttpStatus.CONFLICT);

    private final HttpStatus status;

    StorageErrorCode(HttpStatus status) {
        this.status = status;
    }

    @Override
    public String code() {
        return name();
    }

    @Override
    public HttpStatus status() {
        return status;
    }
}
