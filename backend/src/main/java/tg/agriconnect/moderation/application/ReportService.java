package tg.agriconnect.moderation.application;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tg.agriconnect.common.error.BusinessException;
import tg.agriconnect.common.ratelimit.RateLimitPolicy;
import tg.agriconnect.common.ratelimit.RateLimiter;
import tg.agriconnect.identity.PublicProfiles;
import tg.agriconnect.marketplace.MarketplaceModeration;
import tg.agriconnect.messaging.MessageModeration;
import tg.agriconnect.moderation.domain.ModerationErrorCode;
import tg.agriconnect.moderation.domain.Report;
import tg.agriconnect.moderation.domain.ReportReason;
import tg.agriconnect.moderation.domain.ReportStatus;
import tg.agriconnect.moderation.domain.ReportTargetType;
import tg.agriconnect.moderation.infrastructure.ReportRepository;

/**
 * Signalements par les utilisateurs (ADR 0012, décision 2) : seulement un contenu que l'auteur du
 * signalement peut voir, un seul signalement ouvert par contenu, 10 par heure.
 */
@Service
public class ReportService {

    static final RateLimitPolicy REPORTS_PER_USER = new RateLimitPolicy("report-user", 10, Duration.ofHours(1));

    public record ReportReceipt(UUID id, ReportTargetType targetType, UUID targetId, Instant createdAt) {}

    private final ReportRepository reports;
    private final MarketplaceModeration marketplace;
    private final MessageModeration messaging;
    private final PublicProfiles profiles;
    private final RateLimiter rateLimiter;

    ReportService(
            ReportRepository reports,
            MarketplaceModeration marketplace,
            MessageModeration messaging,
            PublicProfiles profiles,
            RateLimiter rateLimiter) {
        this.reports = reports;
        this.marketplace = marketplace;
        this.messaging = messaging;
        this.profiles = profiles;
        this.rateLimiter = rateLimiter;
    }

    /**
     * @param canRespond l'auteur peut voir les besoins ouverts (producteur)
     * @throws BusinessException code « introuvable » du contenu s'il n'est pas visible, {@code
     *     REPORT_TARGET_INVALID} (son propre contenu), {@code REPORT_ALREADY_EXISTS}
     */
    @Transactional
    public ReportReceipt create(
            UUID reporter,
            boolean canRespond,
            ReportTargetType targetType,
            UUID targetId,
            ReportReason reason,
            String comment) {
        UUID reported = switch (targetType) {
            case LISTING -> marketplace.listingOwnerFor(reporter, targetId);
            case PURCHASE_REQUEST -> marketplace.openNeedOwnerFor(reporter, canRespond, targetId);
            case MESSAGE -> messaging.authorFor(reporter, targetId);
            case USER -> profiles.requireUserAccount(targetId).id();
        };
        if (reported.equals(reporter)) {
            throw new BusinessException(ModerationErrorCode.REPORT_TARGET_INVALID, "Son propre contenu");
        }
        if (reports.existsByReporterIdAndTargetTypeAndTargetIdAndStatus(
                reporter, targetType, targetId, ReportStatus.OPEN)) {
            throw alreadyExists();
        }
        rateLimiter.consume(REPORTS_PER_USER, reporter.toString());
        Report report = new Report(reporter, targetType, targetId, reported, reason, comment);
        try {
            reports.saveAndFlush(report);
        } catch (DataIntegrityViolationException e) {
            throw alreadyExists();
        }
        return new ReportReceipt(report.getId(), targetType, targetId, report.getCreatedAt());
    }

    private static BusinessException alreadyExists() {
        return new BusinessException(ModerationErrorCode.REPORT_ALREADY_EXISTS, "Déjà signalé");
    }
}
