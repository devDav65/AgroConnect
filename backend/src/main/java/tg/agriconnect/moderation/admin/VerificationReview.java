package tg.agriconnect.moderation.admin;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tg.agriconnect.common.audit.AuditEntry;
import tg.agriconnect.common.audit.AuditLogger;
import tg.agriconnect.common.pagination.PageQuery;
import tg.agriconnect.common.pagination.PageResponse;
import tg.agriconnect.identity.PublicProfiles;
import tg.agriconnect.identity.PublicProfiles.PublicProfile;
import tg.agriconnect.moderation.application.ModerationAuditAction;
import tg.agriconnect.moderation.application.VerificationService;
import tg.agriconnect.moderation.domain.IdentityVerification;
import tg.agriconnect.moderation.infrastructure.IdentityVerificationRepository;
import tg.agriconnect.storage.PrivateDocuments;

/**
 * Revue des vérifications d'identité par l'équipe (ADR 0012). Les URL des pièces (5 minutes) ne
 * sont données que par la fiche, et chaque consultation est journalisée.
 */
@Service
public class VerificationReview {

    public enum Status {
        PENDING,
        APPROVED,
        REJECTED
    }

    public record VerificationSummary(
            UUID id, UUID userId, String displayName, Status status, Instant submittedAt, Instant decidedAt) {}

    /**
     * @param frontUrl URL signée de 5 minutes ; {@code null} une fois les pièces purgées
     */
    public record VerificationDetail(
            UUID id,
            UUID userId,
            String displayName,
            Status status,
            String consentVersion,
            Instant consentedAt,
            Instant submittedAt,
            Instant decidedAt,
            UUID decidedBy,
            String rejectionReason,
            URI frontUrl,
            URI backUrl,
            Instant documentsPurgedAt) {}

    private final IdentityVerificationRepository verifications;
    private final VerificationService service;
    private final PrivateDocuments documents;
    private final PublicProfiles profiles;
    private final AuditLogger audit;

    VerificationReview(
            IdentityVerificationRepository verifications,
            VerificationService service,
            PrivateDocuments documents,
            PublicProfiles profiles,
            AuditLogger audit) {
        this.verifications = verifications;
        this.service = service;
        this.documents = documents;
        this.profiles = profiles;
        this.audit = audit;
    }

    /** File des demandes (les plus anciennes d'abord pour {@code PENDING}). */
    @Transactional(readOnly = true)
    public PageResponse<VerificationSummary> list(Status status, PageQuery query) {
        Sort sort = status == Status.PENDING
                ? Sort.by(Sort.Direction.ASC, "createdAt")
                : Sort.by(Sort.Direction.DESC, "createdAt");
        Page<IdentityVerification> page = status == null
                ? verifications.findAll(PageRequest.of(query.page(), query.size(), sort))
                : verifications.findByStatus(
                        IdentityVerification.Status.valueOf(status.name()),
                        PageRequest.of(query.page(), query.size(), sort));
        Map<UUID, PublicProfile> people = profiles.of(
                page.getContent().stream().map(IdentityVerification::getUserId).collect(Collectors.toSet()));
        List<VerificationSummary> items = page.getContent().stream()
                .map(v -> new VerificationSummary(
                        v.getId(),
                        v.getUserId(),
                        name(people, v.getUserId()),
                        Status.valueOf(v.getStatus().name()),
                        v.getCreatedAt(),
                        v.getDecidedAt()))
                .toList();
        return PageResponse.of(items, query, page.getTotalElements());
    }

    /** Fiche avec les URL des pièces ; consultation journalisée. */
    @Transactional(readOnly = true)
    public VerificationDetail get(UUID id, UUID reviewer) {
        IdentityVerification verification = service.find(id);
        URI front = documents.readUrl(verification.getFrontDocumentId());
        URI back =
                verification.getBackDocumentId() == null ? null : documents.readUrl(verification.getBackDocumentId());
        if (front != null || back != null) {
            audit.record(AuditEntry.of(ModerationAuditAction.VERIFICATION_DOCUMENTS_VIEWED)
                    .actor(reviewer)
                    .target("IDENTITY_VERIFICATION", verification.getId()));
        }
        return detail(verification, front, back);
    }

    @Transactional
    public VerificationDetail approve(UUID id, UUID reviewer) {
        return detail(service.approve(id, reviewer), null, null);
    }

    @Transactional
    public VerificationDetail reject(UUID id, UUID reviewer, String reason) {
        return detail(service.reject(id, reviewer, reason), null, null);
    }

    private VerificationDetail detail(IdentityVerification v, URI front, URI back) {
        Map<UUID, PublicProfile> people = profiles.of(Set.of(v.getUserId()));
        return new VerificationDetail(
                v.getId(),
                v.getUserId(),
                name(people, v.getUserId()),
                Status.valueOf(v.getStatus().name()),
                v.getConsentVersion(),
                v.getConsentedAt(),
                v.getCreatedAt(),
                v.getDecidedAt(),
                v.getDecidedBy(),
                v.getRejectionReason(),
                front,
                back,
                v.getDocumentsPurgedAt());
    }

    private static String name(Map<UUID, PublicProfile> people, UUID id) {
        PublicProfile profile = people.get(id);
        return profile == null ? null : profile.displayName();
    }
}
