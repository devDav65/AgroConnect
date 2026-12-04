package tg.agriconnect.messaging.domain;

import org.springframework.http.HttpStatus;
import tg.agriconnect.common.error.ErrorCode;

/** Codes d'erreur du module messaging (ADR 0011). */
public enum MessagingErrorCode implements ErrorCode {
    /** Conversation inexistante ou dont l'appelant n'est pas participant. */
    CONVERSATION_NOT_FOUND(HttpStatus.NOT_FOUND),
    /**
     * Conversation impossible : appelant ni acheteur ni vendeur de la demande, ou producteur sans
     * proposition sur ce besoin.
     */
    CONVERSATION_SOURCE_INVALID(HttpStatus.CONFLICT),
    /** Message inexistant ou dans une conversation de l'appelant. */
    MESSAGE_NOT_FOUND(HttpStatus.NOT_FOUND),
    /** Seul l'auteur peut supprimer son message. */
    MESSAGE_NOT_ALLOWED(HttpStatus.FORBIDDEN);

    private final HttpStatus status;

    MessagingErrorCode(HttpStatus status) {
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
