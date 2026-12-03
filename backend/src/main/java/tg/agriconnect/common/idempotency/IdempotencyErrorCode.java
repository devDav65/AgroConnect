package tg.agriconnect.common.idempotency;

import org.springframework.http.HttpStatus;
import tg.agriconnect.common.error.ErrorCode;

/** Erreurs liées à l'en-tête {@code Idempotency-Key}. */
public enum IdempotencyErrorCode implements ErrorCode {
    /** Clé absente de format attendu (1 à 100 caractères : lettres, chiffres, - et _). */
    IDEMPOTENCY_KEY_INVALID(HttpStatus.BAD_REQUEST),
    /** Même clé réutilisée avec un autre corps de requête. */
    IDEMPOTENCY_KEY_REUSED(HttpStatus.UNPROCESSABLE_CONTENT),
    /** Requête avec la même clé encore en cours de traitement : réessayer un peu plus tard. */
    IDEMPOTENCY_REQUEST_IN_PROGRESS(HttpStatus.CONFLICT);

    private final HttpStatus status;

    IdempotencyErrorCode(HttpStatus status) {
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
