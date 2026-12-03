package tg.agriconnect.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tg.agriconnect.common.audit.AuditLogFilter;
import tg.agriconnect.common.audit.AuditLogReader;
import tg.agriconnect.common.audit.AuditLogRecord;
import tg.agriconnect.common.error.BusinessException;
import tg.agriconnect.common.error.CommonErrorCode;
import tg.agriconnect.common.infrastructure.OpenApiConfig;
import tg.agriconnect.common.pagination.PageQuery;
import tg.agriconnect.common.pagination.PageResponse;
import tg.agriconnect.identity.admin.UserStatistics;

/** Consultation du journal d'audit ({@code audit:read}), du plus récent au plus ancien. */
@RestController
@RequestMapping("/api/v1/admin/audit-logs")
@Validated
@SecurityRequirement(name = OpenApiConfig.BEARER)
@Tag(name = "Back-office — journal d'audit", description = "Qui a fait quoi, quand, sur quoi")
class AdminAuditController {

    @Schema(description = "Entrée du journal d'audit ; actorName est le nom affiché actuel de l'acteur")
    record AuditLogEntry(
            UUID id,
            Instant occurredAt,
            UUID actorId,
            String actorName,
            String action,
            String targetType,
            UUID targetId,
            String ipAddress,
            String userAgent,
            Map<String, Object> before,
            Map<String, Object> after) {}

    private final AuditLogReader reader;
    private final UserStatistics statistics;

    AdminAuditController(AuditLogReader reader, UserStatistics statistics) {
        this.reader = reader;
        this.statistics = statistics;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('audit:read')")
    @Operation(
            summary = "Consulter le journal d'audit",
            description = "Filtres facultatifs ; période [from, to[ en ISO 8601 UTC.")
    PageResponse<AuditLogEntry> search(
            @RequestParam(required = false) UUID actorId,
            @RequestParam(required = false) @Pattern(regexp = "^[A-Z][A-Z_]{0,63}$") String action,
            @RequestParam(required = false) @Pattern(regexp = "^[A-Z][A-Z_]{0,63}$") String targetType,
            @RequestParam(required = false) UUID targetId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @Valid @ParameterObject PageQuery page) {
        if (from != null && to != null && !from.isBefore(to)) {
            throw new BusinessException(
                    CommonErrorCode.VALIDATION_FAILED, "Période invalide", Map.of("from", from, "to", to));
        }
        PageResponse<AuditLogRecord> records =
                reader.search(new AuditLogFilter(actorId, action, targetType, targetId, from, to), page);
        Set<UUID> actors = records.items().stream()
                .map(AuditLogRecord::actorId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, String> names = statistics.displayNames(actors);
        return records.map(r -> new AuditLogEntry(
                r.id(),
                r.occurredAt(),
                r.actorId(),
                r.actorId() == null ? null : names.get(r.actorId()),
                r.action(),
                r.targetType(),
                r.targetId(),
                r.ipAddress(),
                r.userAgent(),
                r.before(),
                r.after()));
    }
}
