package tg.agriconnect.moderation.domain;

import org.springframework.http.HttpStatus;
import tg.agriconnect.common.error.ErrorCode;

/** Codes d'erreur du module moderation (ADR 0012). */
public enum ModerationErrorCode implements ErrorCode {
    VERIFICATION_NOT_FOUND(HttpStatus.NOT_FOUND),
    VERIFICATION_ALREADY_PENDING(HttpStatus.CONFLICT),
    VERIFICATION_ALREADY_VERIFIED(HttpStatus.CONFLICT),
    VERIFICATION_CONSENT_REQUIRED(HttpStatus.BAD_REQUEST),
    VERIFICATION_ALREADY_DECIDED(HttpStatus.CONFLICT);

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
