package tg.agriconnect.identity.admin;

import tg.agriconnect.common.audit.AuditAction;

/** Actions du back-office sur les comptes, consignées dans {@code audit_logs}. */
enum AdministrationAuditAction implements AuditAction {
    USER_SUSPENDED,
    USER_REACTIVATED,
    USER_ROLE_GRANTED,
    USER_ROLE_REVOKED,
    ADMIN_ACCOUNT_CREATED,
    ADMIN_ACCOUNT_DEACTIVATED,
    ADMIN_ACCOUNT_REACTIVATED,
    ADMIN_ROLE_CHANGED,
    ADMIN_MFA_RESET;

    @Override
    public String code() {
        return name();
    }
}
