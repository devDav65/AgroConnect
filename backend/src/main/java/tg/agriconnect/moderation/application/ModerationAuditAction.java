package tg.agriconnect.moderation.application;

import tg.agriconnect.common.audit.AuditAction;

/** Actions de modération consignées dans {@code audit_logs} (ADR 0012). */
public enum ModerationAuditAction implements AuditAction {
    VERIFICATION_SUBMITTED,
    VERIFICATION_DOCUMENTS_VIEWED,
    VERIFICATION_APPROVED,
    VERIFICATION_REJECTED,
    VERIFICATION_DOCUMENTS_PURGED,
    REPORTED_MESSAGES_VIEWED,
    REPORT_DISMISSED,
    LISTING_REMOVED,
    MESSAGE_HIDDEN,
    REPORTED_USER_SUSPENDED,
    DISPUTE_RESOLVED,
    DISPUTE_REJECTED;

    @Override
    public String code() {
        return name();
    }
}
