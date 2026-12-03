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
    SMS_DELIVERY_FAILED(HttpStatus.SERVICE_UNAVAILABLE),
    /** Mot de passe refusé ; {@code reason} : TOO_SHORT, TOO_LONG, TOO_COMMON, CONTAINS_PHONE_NUMBER. */
    PASSWORD_TOO_WEAK(HttpStatus.BAD_REQUEST),
    /** Rôle demandé à l'inscription qui n'est pas libre (attribué par un admin ou interne). */
    ROLE_NOT_SELF_ASSIGNABLE(HttpStatus.BAD_REQUEST),
    /** Numéro déjà inscrit (cas de course : normalement le SMS d'inscription ne contient pas de code). */
    PHONE_ALREADY_REGISTERED(HttpStatus.CONFLICT),
    /** Numéro ou mot de passe incorrect (sans préciser lequel). */
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED),
    /** Compte suspendu (connu seulement si le mot de passe est correct). */
    ACCOUNT_SUSPENDED(HttpStatus.FORBIDDEN),
    /** Refresh token inconnu, expiré ou de session révoquée : se reconnecter. */
    INVALID_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED),
    /** Refresh token déjà utilisé : la session est révoquée par sécurité, se reconnecter. */
    REFRESH_TOKEN_REUSED(HttpStatus.UNAUTHORIZED),
    /** Mot de passe actuel incorrect lors d'un changement de mot de passe. */
    CURRENT_PASSWORD_INVALID(HttpStatus.BAD_REQUEST),
    /** Session inconnue ou appartenant à un autre utilisateur. */
    SESSION_NOT_FOUND(HttpStatus.NOT_FOUND),
    /** Compte introuvable (ex. supprimé alors que son access token est encore valable). */
    USER_NOT_FOUND(HttpStatus.NOT_FOUND),
    /** Connexion admin : défi inconnu, expiré, déjà utilisé ou d'une autre étape. Recommencer. */
    ADMIN_CHALLENGE_INVALID(HttpStatus.UNAUTHORIZED),
    /** Code TOTP ou code de secours faux ; {@code remainingAttempts} indique les essais restants. */
    MFA_CODE_INVALID(HttpStatus.UNAUTHORIZED),
    /** Nouveau mot de passe identique au mot de passe temporaire. */
    PASSWORD_UNCHANGED(HttpStatus.BAD_REQUEST),
    // Back-office (lot 3)
    /** Action impossible dans le statut actuel du compte (ex. suspendre un compte déjà suspendu). */
    ACCOUNT_STATUS_CONFLICT(HttpStatus.CONFLICT),
    /** Rôle non attribuable par cette action (rôle interne côté utilisateurs, ou l'inverse). */
    ROLE_NOT_ASSIGNABLE(HttpStatus.BAD_REQUEST),
    /** Un compte garde toujours au moins un rôle. */
    LAST_ROLE(HttpStatus.CONFLICT),
    /** Un admin ne peut pas agir ainsi sur son propre compte (se suspendre, se rétrograder…). */
    CANNOT_TARGET_SELF(HttpStatus.FORBIDDEN),
    /** L'action laisserait le back-office sans SUPER_ADMIN actif. */
    LAST_SUPER_ADMIN(HttpStatus.CONFLICT),
    /** Numéro déjà utilisé par un autre compte (création d'un compte interne). */
    PHONE_ALREADY_USED(HttpStatus.CONFLICT);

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
