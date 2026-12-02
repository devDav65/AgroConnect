package tg.agriconnect.common.audit;

/**
 * Action journalisée, identifiée par un code stable (colonne {@code audit_logs.action}). Chaque
 * module définit ses actions dans un enum qui implémente cette interface (ex. {@code
 * IdentityAuditAction.LOGIN_FAILED}).
 */
public interface AuditAction {

    /** Code stable en MAJUSCULES_SOULIGNÉES, 64 caractères au plus. */
    String code();
}
