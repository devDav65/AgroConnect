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
    LOGOUT;

    @Override
    public String code() {
        return name();
    }
}
