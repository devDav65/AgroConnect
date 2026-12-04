package tg.agriconnect.moderation.application;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tg.agriconnect.common.audit.AuditEntry;
import tg.agriconnect.common.audit.AuditLogger;
import tg.agriconnect.common.error.BusinessException;
import tg.agriconnect.common.ratelimit.RateLimitPolicy;
import tg.agriconnect.common.ratelimit.RateLimiter;
import tg.agriconnect.identity.AccountVerification;
import tg.agriconnect.identity.domain.VerificationStatus;
import tg.agriconnect.moderation.domain.IdentityVerification;
import tg.agriconnect.moderation.domain.ModerationErrorCode;
import tg.agriconnect.moderation.infrastructure.IdentityVerificationRepository;
import tg.agriconnect.notification.NotificationRequested;
import tg.agriconnect.notification.NotificationSubject;
import tg.agriconnect.notification.NotificationType;
import tg.agriconnect.storage.PrivateDocuments;

/**
 * Vérification d'identité (ADR 0012, décision 1) : dépôt des pièces avec consentement, décision
 * de l'équipe, purge des pièces 30 jours après la décision.
 */
@Service
public class VerificationService {

    /**
     * Version du texte de consentement affiché par les clients. TODO(verify) : texte définitif et
     * liste des pièces acceptées à valider par le propriétaire.
     */
    public static final String CONSENT_VERSION = "identity-2026-12";

    static final Duration DOCUMENT_RETENTION = Duration.ofDays(30);
    static final RateLimitPolicy SUBMISSIONS_PER_USER =
            new RateLimitPolicy("verification-submit-user", 3, Duration.ofDays(1));
    static final String TARGET = "IDENTITY_VERIFICATION";

    private static final Logger log = LoggerFactory.getLogger(VerificationService.class);

    /** Demande vue par son auteur : jamais les pièces elles-mêmes. */
    public record MyVerification(
            VerificationStatus accountStatus,
            UUID requestId,
            IdentityVerification.Status requestStatus,
            String rejectionReason,
            Instant submittedAt,
            Instant decidedAt) {}

    private final IdentityVerificationRepository verifications;
    private final PrivateDocuments documents;
    private final AccountVerification accounts;
    private final AuditLogger audit;
    private final RateLimiter rateLimiter;
    private final ApplicationEventPublisher events;

    VerificationService(
            IdentityVerificationRepository verifications,
            PrivateDocuments documents,
            AccountVerification accounts,
            AuditLogger audit,
            RateLimiter rateLimiter,
            ApplicationEventPublisher events) {
        this.verifications = verifications;
        this.documents = documents;
        this.accounts = accounts;
        this.audit = audit;
        this.rateLimiter = rateLimiter;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public MyVerification mine(UUID userId) {
        VerificationStatus status = accounts.status(userId);
        return verifications
                .findFirstByUserIdOrderByCreatedAtDesc(userId)
                .map(v -> new MyVerification(
                        status, v.getId(), v.getStatus(), v.getRejectionReason(), v.getCreatedAt(), v.getDecidedAt()))
                .orElse(new MyVerification(status, null, null, null, null, null));
    }

    /**
     * Dépose une demande : pièces confirmées (réencodées sans métadonnées), consentement
     * enregistré, compte {@code PENDING}.
     */
    @Transactional
    public MyVerification submit(UUID userId, UUID frontDocumentId, UUID backDocumentId, boolean consent) {
        if (!consent) {
            throw new BusinessException(ModerationErrorCode.VERIFICATION_CONSENT_REQUIRED, "Consentement requis");
        }
        VerificationStatus status = accounts.status(userId);
        if (status == VerificationStatus.VERIFIED) {
            throw new BusinessException(ModerationErrorCode.VERIFICATION_ALREADY_VERIFIED, "Compte déjà vérifié");
        }
        if (status == VerificationStatus.PENDING
                || verifications.existsByUserIdAndStatus(userId, IdentityVerification.Status.PENDING)) {
            throw new BusinessException(ModerationErrorCode.VERIFICATION_ALREADY_PENDING, "Demande déjà en cours");
        }
        if (frontDocumentId.equals(backDocumentId)) {
            throw new BusinessException(
                    tg.agriconnect.common.error.CommonErrorCode.VALIDATION_FAILED, "Recto et verso identiques");
        }
        rateLimiter.consume(SUBMISSIONS_PER_USER, userId.toString());
        documents.confirm(userId, frontDocumentId);
        if (backDocumentId != null) {
            documents.confirm(userId, backDocumentId);
        }
        IdentityVerification verification =
                new IdentityVerification(userId, frontDocumentId, backDocumentId, CONSENT_VERSION, Instant.now());
        try {
            verifications.saveAndFlush(verification);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(ModerationErrorCode.VERIFICATION_ALREADY_PENDING, "Demande déjà en cours");
        }
        accounts.change(userId, VerificationStatus.PENDING);
        audit.record(AuditEntry.of(ModerationAuditAction.VERIFICATION_SUBMITTED)
                .actor(userId)
                .target(TARGET, verification.getId())
                .after(Map.of(
                        "consentVersion",
                        CONSENT_VERSION,
                        "documents",
                        verification.documentIds().size())));
        return mine(userId);
    }

    // --- Équipe AgriConnect (back-office) ---------------------------------------------------------

    /** Demande par identifiant (back-office). */
    public IdentityVerification find(UUID id) {
        return verifications
                .findById(id)
                .orElseThrow(
                        () -> new BusinessException(ModerationErrorCode.VERIFICATION_NOT_FOUND, "Demande introuvable"));
    }

    @Transactional
    public IdentityVerification approve(UUID id, UUID reviewer) {
        IdentityVerification verification = find(id);
        verification.approve(reviewer, Instant.now());
        verifications.saveAndFlush(verification);
        accounts.change(verification.getUserId(), VerificationStatus.VERIFIED);
        decided(
                verification,
                reviewer,
                ModerationAuditAction.VERIFICATION_APPROVED,
                NotificationType.VERIFICATION_APPROVED);
        return verification;
    }

    @Transactional
    public IdentityVerification reject(UUID id, UUID reviewer, String reason) {
        IdentityVerification verification = find(id);
        verification.reject(reviewer, reason, Instant.now());
        verifications.saveAndFlush(verification);
        accounts.change(verification.getUserId(), VerificationStatus.REJECTED);
        decided(
                verification,
                reviewer,
                ModerationAuditAction.VERIFICATION_REJECTED,
                NotificationType.VERIFICATION_REJECTED);
        return verification;
    }

    private void decided(
            IdentityVerification verification, UUID reviewer, ModerationAuditAction action, NotificationType type) {
        audit.record(AuditEntry.of(action)
                .actor(reviewer)
                .target(TARGET, verification.getId())
                .before(Map.of("status", IdentityVerification.Status.PENDING.name()))
                .after(
                        verification.getRejectionReason() == null
                                ? Map.of("status", verification.getStatus().name())
                                : Map.of(
                                        "status",
                                        verification.getStatus().name(),
                                        "reason",
                                        verification.getRejectionReason())));
        events.publishEvent(new NotificationRequested(
                verification.getUserId(), type, NotificationSubject.ACCOUNT, verification.getId(), null, null));
    }

    /** Purge quotidienne : pièces supprimées 30 jours après la décision ; la décision reste. */
    @Scheduled(initialDelayString = "PT15M", fixedDelayString = "PT6H")
    @Transactional
    public int purgeDecidedDocuments() {
        Instant now = Instant.now();
        var due = verifications.findTop100ByDecidedAtBeforeAndDocumentsPurgedAtIsNull(now.minus(DOCUMENT_RETENTION));
        for (IdentityVerification verification : due) {
            documents.purge(verification.documentIds());
            verification.markDocumentsPurged(now);
            audit.record(AuditEntry.of(ModerationAuditAction.VERIFICATION_DOCUMENTS_PURGED)
                    .target(TARGET, verification.getId()));
        }
        if (!due.isEmpty()) {
            log.info("Pièces d'identité purgées : {} demande(s)", due.size());
        }
        return due.size();
    }
}
