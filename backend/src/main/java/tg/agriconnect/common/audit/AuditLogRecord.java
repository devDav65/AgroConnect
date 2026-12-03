package tg.agriconnect.common.audit;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Entrée de {@code audit_logs} telle que lue (les états avant/après sont des objets JSON). */
public record AuditLogRecord(
        UUID id,
        Instant occurredAt,
        UUID actorId,
        String action,
        String targetType,
        UUID targetId,
        String ipAddress,
        String userAgent,
        Map<String, Object> before,
        Map<String, Object> after) {}
