package tg.agriconnect.identity.domain;

/** Motif de révocation d'une session (colonne {@code user_sessions.revoke_reason}). */
public enum SessionRevocationReason {
    LOGOUT,
    REVOKED_BY_USER,
    PASSWORD_CHANGED,
    PASSWORD_RESET,
    /** Un refresh token déjà échangé a été présenté de nouveau : vol probable (ADR 0003). */
    TOKEN_REUSE,
    ACCOUNT_SUSPENDED,
    /** MFA d'un compte interne réinitialisée par un SUPER_ADMIN (ADR 0005). */
    MFA_RESET,
    /** Rôle interne changé : le compte se reconnecte avec ses nouveaux droits. */
    ROLE_CHANGED
}
