package tg.agriconnect.common.error;

import org.springframework.http.HttpStatus;

/**
 * Code d'erreur métier stable, renvoyé dans le champ {@code code} des Problem Details. Chaque
 * module définit ses propres codes dans un enum qui implémente cette interface (ex. {@code
 * IdentityErrorCode.OTP_EXPIRED}).
 */
public interface ErrorCode {

    /** Identifiant stable en MAJUSCULES_SOULIGNÉES, utilisé par les clients pour l'i18n. */
    String code();

    HttpStatus status();
}
