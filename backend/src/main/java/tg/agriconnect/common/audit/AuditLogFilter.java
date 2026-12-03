package tg.agriconnect.common.audit;

import java.time.Instant;
import java.util.UUID;

/**
 * Critères de recherche dans {@code audit_logs} ; un critère {@code null} est ignoré. {@code from}
 * inclus, {@code to} exclu.
 */
public record AuditLogFilter(UUID actorId, String action, String targetType, UUID targetId, Instant from, Instant to) {

    public static AuditLogFilter none() {
        return new AuditLogFilter(null, null, null, null, null, null);
    }
}
