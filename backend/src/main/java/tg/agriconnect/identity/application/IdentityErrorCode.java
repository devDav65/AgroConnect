package tg.agriconnect.identity.application;

import org.springframework.http.HttpStatus;
import tg.agriconnect.common.error.ErrorCode;

/** Codes d'erreur métier du module identity (champ {@code code} des Problem Details). */
public enum IdentityErrorCode implements ErrorCode {
    /** Code faux ; {@code remainingAttempts} indique les essais restants. */
    OTP_INVALID(HttpStatus.BAD_REQUEST),
    /** Aucun code en cours (expiré, déjà utilisé ou jamais demandé) : en demander un nouveau. */
    OTP_EXPIRED(HttpStatus.BAD_REQUEST),
    /** Trop d'essais : le code est annulé, en demander un nouveau. */
    OTP_TOO_MANY_ATTEMPTS(HttpStatus.BAD_REQUEST),
    /** Nouveau code demandé trop tôt ; {@code retryAfterSeconds} indique l'attente. */
    OTP_RESEND_TOO_EARLY(HttpStatus.TOO_MANY_REQUESTS),
    /** Le fournisseur SMS n'a pas pu envoyer le message. */
    SMS_DELIVERY_FAILED(HttpStatus.SERVICE_UNAVAILABLE);

    private final HttpStatus status;

    IdentityErrorCode(HttpStatus status) {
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
