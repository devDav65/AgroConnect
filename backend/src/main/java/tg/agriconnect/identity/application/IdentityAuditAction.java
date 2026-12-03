package tg.agriconnect.identity.application;

import tg.agriconnect.common.audit.AuditAction;

/** Actions du module identity consignées dans {@code audit_logs}. */
enum IdentityAuditAction implements AuditAction {
    USER_REGISTERED,
    LOGIN_SUCCEEDED,
    /** Numéro inconnu ou mot de passe faux. */
    LOGIN_FAILED,
    /** Mot de passe correct mais connexion refusée (compte suspendu, supprimé ou interne). */
    LOGIN_REFUSED,
    /** Refresh token déjà échangé présenté de nouveau : session révoquée. */
    REFRESH_TOKEN_REUSED,
    /** Refresh token échangé rejoué pendant la période de grâce par le même appareil (ADR 0004). */
    REFRESH_TOKEN_GRACE_REPLAYED,
    LOGOUT,
    /** Mot de passe réinitialisé par OTP : toutes les sessions sont révoquées. */
    PASSWORD_RESET,
    /** Mot de passe changé par l'utilisateur connecté : ses autres sessions sont révoquées. */
    PASSWORD_CHANGED,
    /** Session révoquée par l'utilisateur depuis la liste de ses appareils. */
    SESSION_REVOKED,
    /** Premier super-admin créé au démarrage depuis les variables d'environnement. */
    SUPER_ADMIN_BOOTSTRAPPED,
    // Back-office (ADR 0005)
    /** Numéro inconnu, mot de passe faux ou compte non interne sur la connexion admin. */
    ADMIN_LOGIN_FAILED,
    /** Mot de passe correct mais compte interne suspendu ou supprimé. */
    ADMIN_LOGIN_REFUSED,
    /** Mot de passe et MFA vérifiés : session admin ouverte. */
    ADMIN_LOGIN_SUCCEEDED,
    /** Mot de passe temporaire remplacé à la première connexion. */
    ADMIN_TEMPORARY_PASSWORD_REPLACED,
    /** Application d'authentification enrôlée, codes de secours émis. */
    ADMIN_MFA_ENROLLED,
    /** Code TOTP ou code de secours faux. */
    ADMIN_MFA_FAILED,
    /** Connexion avec un code de secours (usage unique). */
    ADMIN_BACKUP_CODE_USED;

    @Override
    public String code() {
        return name();
    }
}
