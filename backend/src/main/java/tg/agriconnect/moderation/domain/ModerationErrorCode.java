package tg.agriconnect.moderation.domain;

import org.springframework.http.HttpStatus;
import tg.agriconnect.common.error.ErrorCode;

/** Codes d'erreur du module moderation (ADR 0012). */
public enum ModerationErrorCode implements ErrorCode {
    VERIFICATION_NOT_FOUND(HttpStatus.NOT_FOUND),
    VERIFICATION_ALREADY_PENDING(HttpStatus.CONFLICT),
    VERIFICATION_ALREADY_VERIFIED(HttpStatus.CONFLICT),
    VERIFICATION_CONSENT_REQUIRED(HttpStatus.BAD_REQUEST),
    VERIFICATION_ALREADY_DECIDED(HttpStatus.CONFLICT),
    REPORT_NOT_FOUND(HttpStatus.NOT_FOUND),
    /** Un signalement ouvert existe déjà pour ce contenu et cet auteur. */
    REPORT_ALREADY_EXISTS(HttpStatus.CONFLICT),
    /** Signalement de son propre contenu ou de son propre compte. */
    REPORT_TARGET_INVALID(HttpStatus.UNPROCESSABLE_CONTENT),
    REPORT_ALREADY_RESOLVED(HttpStatus.CONFLICT),
    /** Action qui ne correspond pas au type de contenu signalé. */
    REPORT_ACTION_INVALID(HttpStatus.CONFLICT),
    /** Commande pas terminée (reçue et paiement confirmé), ou délai de 14 jours dépassé. */
    RATING_NOT_ALLOWED(HttpStatus.CONFLICT),
    RATING_ALREADY_EXISTS(HttpStatus.CONFLICT),
    DISPUTE_NOT_FOUND(HttpStatus.NOT_FOUND),
    /** Commande annulée, ou plus de 30 jours après sa fin. */
    DISPUTE_NOT_ALLOWED(HttpStatus.CONFLICT),
    DISPUTE_ALREADY_OPEN(HttpStatus.CONFLICT),
    DISPUTE_ALREADY_CLOSED(HttpStatus.CONFLICT);

    private final HttpStatus status;

    ModerationErrorCode(HttpStatus status) {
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
