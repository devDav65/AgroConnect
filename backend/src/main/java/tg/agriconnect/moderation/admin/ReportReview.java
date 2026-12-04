package tg.agriconnect.moderation.admin;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tg.agriconnect.common.audit.AuditEntry;
import tg.agriconnect.common.audit.AuditLogger;
import tg.agriconnect.common.error.BusinessException;
import tg.agriconnect.common.pagination.PageQuery;
import tg.agriconnect.common.pagination.PageResponse;
import tg.agriconnect.identity.PublicProfiles;
import tg.agriconnect.identity.PublicProfiles.PublicProfile;
import tg.agriconnect.identity.admin.UserAdministration;
import tg.agriconnect.marketplace.MarketplaceModeration;
import tg.agriconnect.marketplace.MarketplaceModeration.ContentFacts;
import tg.agriconnect.messaging.MessageModeration;
import tg.agriconnect.messaging.MessageModeration.ContextMessage;
import tg.agriconnect.moderation.application.ModerationAuditAction;
import tg.agriconnect.moderation.domain.ModerationErrorCode;
import tg.agriconnect.moderation.domain.Report;
import tg.agriconnect.moderation.domain.ReportReason;
import tg.agriconnect.moderation.domain.ReportResolution;
import tg.agriconnect.moderation.domain.ReportStatus;
import tg.agriconnect.moderation.domain.ReportTargetType;
import tg.agriconnect.moderation.infrastructure.ReportRepository;

/**
 * Traitement des signalements par l'équipe (ADR 0012, décisions 3 et 4) : classer sans suite,
 * retirer l'annonce, masquer le message, suspendre le compte. Une mesure clôt tous les
 * signalements ouverts du même contenu. Toute décision et toute consultation de messages est
 * journalisée.
 */
@Service
public class ReportReview {

    static final String TARGET = "REPORT";

    public record Person(UUID id, String displayName) {}

    public record ReportSummary(
            UUID id,
            ReportTargetType targetType,
            UUID targetId,
            ReportReason reason,
            ReportStatus status,
            ReportResolution resolution,
            Person reporter,
            Person reportedUser,
            Instant createdAt) {}

    /** Message du contexte, avec le nom de son auteur. */
    public record ReportedMessage(
            UUID id,
            Person author,
            String body,
            boolean deleted,
            boolean hidden,
            Instant createdAt,
            boolean reported) {}

    /**
     * @param content annonce ou besoin signalé (absent pour un message ou un compte)
     * @param messages message signalé et ses 5 précédents (consultation journalisée)
     * @param openReportsOnTarget signalements encore ouverts sur ce même contenu
     */
    public record ReportDetail(
            UUID id,
            ReportTargetType targetType,
            UUID targetId,
            ReportReason reason,
            String comment,
            ReportStatus status,
            ReportResolution resolution,
            String resolutionNote,
            Instant resolvedAt,
            UUID resolvedBy,
            Person reporter,
            Person reportedUser,
            Instant createdAt,
            ContentFacts content,
            List<ReportedMessage> messages,
            long openReportsOnTarget) {}

    private final ReportRepository reports;
    private final MarketplaceModeration marketplace;
    private final MessageModeration messaging;
    private final UserAdministration users;
    private final PublicProfiles profiles;
    private final AuditLogger audit;

    ReportReview(
            ReportRepository reports,
            MarketplaceModeration marketplace,
            MessageModeration messaging,
            UserAdministration users,
            PublicProfiles profiles,
            AuditLogger audit) {
        this.reports = reports;
        this.marketplace = marketplace;
        this.messaging = messaging;
        this.users = users;
        this.profiles = profiles;
        this.audit = audit;
    }

    /** File : ouverts les plus anciens d'abord, sinon les plus récents d'abord. */
    @Transactional(readOnly = true)
    public PageResponse<ReportSummary> list(ReportStatus status, ReportTargetType targetType, PageQuery query) {
        Sort sort = status == ReportStatus.OPEN
                ? Sort.by(Sort.Direction.ASC, "createdAt")
                : Sort.by(Sort.Direction.DESC, "createdAt");
        Page<Report> page = reports.search(status, targetType, PageRequest.of(query.page(), query.size(), sort));
        Set<UUID> ids = new HashSet<>();
        page.forEach(report -> {
            ids.add(report.getReporterId());
            ids.add(report.getReportedUserId());
        });
        Map<UUID, PublicProfile> people = profiles.of(ids);
        List<ReportSummary> items = page.getContent().stream()
                .map(r -> new ReportSummary(
                        r.getId(),
                        r.getTargetType(),
                        r.getTargetId(),
                        r.getReason(),
                        r.getStatus(),
                        r.getResolution(),
                        person(people, r.getReporterId()),
                        person(people, r.getReportedUserId()),
                        r.getCreatedAt()))
                .toList();
        return PageResponse.of(items, query, page.getTotalElements());
    }

    /** Fiche : contenu signalé ; pour un message, le contexte (consultation journalisée). */
    @Transactional(readOnly = true)
    public ReportDetail get(UUID id, UUID moderator) {
        return detail(require(id), moderator, true);
    }

    private ReportDetail detail(Report report, UUID moderator, boolean auditView) {
        ContentFacts content = switch (report.getTargetType()) {
            case LISTING -> marketplace.listing(report.getTargetId()).orElse(null);
            case PURCHASE_REQUEST ->
                marketplace.purchaseRequest(report.getTargetId()).orElse(null);
            case MESSAGE, USER -> null;
        };
        List<ContextMessage> context = List.of();
        if (report.getTargetType() == ReportTargetType.MESSAGE) {
            context = messaging.context(report.getTargetId());
        }
        if (auditView && report.getTargetType() == ReportTargetType.MESSAGE) {
            audit.record(AuditEntry.of(ModerationAuditAction.REPORTED_MESSAGES_VIEWED)
                    .actor(moderator)
                    .target(TARGET, report.getId())
                    .after(Map.of("messageId", report.getTargetId().toString(), "messages", context.size())));
        }
        Set<UUID> ids = new HashSet<>(Set.of(report.getReporterId(), report.getReportedUserId()));
        context.forEach(message -> ids.add(message.authorId()));
        Map<UUID, PublicProfile> people = profiles.of(ids);
        return new ReportDetail(
                report.getId(),
                report.getTargetType(),
                report.getTargetId(),
                report.getReason(),
                report.getComment(),
                report.getStatus(),
                report.getResolution(),
                report.getResolutionNote(),
                report.getResolvedAt(),
                report.getResolvedBy(),
                person(people, report.getReporterId()),
                person(people, report.getReportedUserId()),
                report.getCreatedAt(),
                content,
                context.stream()
                        .map(m -> new ReportedMessage(
                                m.id(),
                                person(people, m.authorId()),
                                m.body(),
                                m.deleted(),
                                m.hidden(),
                                m.createdAt(),
                                m.reported()))
                        .toList(),
                reports.findByTargetTypeAndTargetIdAndStatus(
                                report.getTargetType(), report.getTargetId(), ReportStatus.OPEN)
                        .size());
    }

    /** Classement sans suite de ce signalement. */
    @Transactional
    public ReportDetail dismiss(UUID id, UUID moderator, String note) {
        Report report = requireOpen(id);
        report.resolve(ReportResolution.NONE, note, moderator, Instant.now());
        reports.saveAndFlush(report);
        record(ModerationAuditAction.REPORT_DISMISSED, report, moderator, note);
        return detail(report, moderator, false);
    }

    /** Retrait définitif de l'annonce signalée ; le vendeur est notifié avec le motif. */
    @Transactional
    public ReportDetail removeListing(UUID id, UUID moderator, String reason) {
        Report report = requireOpen(id, ReportTargetType.LISTING);
        marketplace.removeListing(report.getTargetId(), reason, moderator);
        return actioned(
                report, ReportResolution.LISTING_REMOVED, ModerationAuditAction.LISTING_REMOVED, moderator, reason);
    }

    /** Masquage du message signalé (texte retiré pour les participants). */
    @Transactional
    public ReportDetail hideMessage(UUID id, UUID moderator, String reason) {
        Report report = requireOpen(id, ReportTargetType.MESSAGE);
        messaging.hide(report.getTargetId());
        return actioned(
                report, ReportResolution.MESSAGE_HIDDEN, ModerationAuditAction.MESSAGE_HIDDEN, moderator, reason);
    }

    /** Suspension du compte signalé (sessions révoquées, historique du compte). */
    @Transactional
    public ReportDetail suspendUser(UUID id, UUID moderator, String reason) {
        Report report = requireOpen(id);
        users.suspend(report.getReportedUserId(), reason, moderator);
        return actioned(
                report,
                ReportResolution.USER_SUSPENDED,
                ModerationAuditAction.REPORTED_USER_SUSPENDED,
                moderator,
                reason);
    }

    private ReportDetail actioned(
            Report report, ReportResolution resolution, ModerationAuditAction action, UUID moderator, String reason) {
        Instant now = Instant.now();
        for (Report open : reports.findByTargetTypeAndTargetIdAndStatus(
                report.getTargetType(), report.getTargetId(), ReportStatus.OPEN)) {
            open.resolve(resolution, reason, moderator, now);
        }
        reports.flush();
        record(action, report, moderator, reason);
        return detail(report, moderator, false);
    }

    private void record(ModerationAuditAction action, Report report, UUID moderator, String note) {
        Map<String, Object> after = new java.util.LinkedHashMap<>();
        after.put("targetType", report.getTargetType().name());
        after.put("targetId", report.getTargetId().toString());
        after.put("reportedUserId", report.getReportedUserId().toString());
        if (note != null && !note.isBlank()) {
            after.put("note", note.strip());
        }
        audit.record(AuditEntry.of(action)
                .actor(moderator)
                .target(TARGET, report.getId())
                .before(Map.of("status", ReportStatus.OPEN.name()))
                .after(after));
    }

    private Report require(UUID id) {
        return reports.findById(id)
                .orElseThrow(
                        () -> new BusinessException(ModerationErrorCode.REPORT_NOT_FOUND, "Signalement introuvable"));
    }

    private Report requireOpen(UUID id) {
        Report report = require(id);
        if (report.getStatus() != ReportStatus.OPEN) {
            throw new BusinessException(ModerationErrorCode.REPORT_ALREADY_RESOLVED, "Signalement déjà traité");
        }
        return report;
    }

    private Report requireOpen(UUID id, ReportTargetType expected) {
        Report report = requireOpen(id);
        if (report.getTargetType() != expected) {
            throw new BusinessException(
                    ModerationErrorCode.REPORT_ACTION_INVALID, "Action sans rapport avec le contenu");
        }
        return report;
    }

    private static Person person(Map<UUID, PublicProfile> people, UUID id) {
        PublicProfile profile = people.get(id);
        return new Person(id, profile != null ? profile.displayName() : null);
    }
}
