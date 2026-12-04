package tg.agriconnect.moderation.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import tg.agriconnect.common.domain.BaseEntity;
import tg.agriconnect.common.error.BusinessException;

/** Demande de vérification d'identité (ADR 0012) : pièces, consentement, décision. */
@Entity
@Table(name = "identity_verifications")
public class IdentityVerification extends BaseEntity {

    public static final int REASON_MAX_LENGTH = 300;

    public enum Status {
        PENDING,
        APPROVED,
        REJECTED
    }

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private Status status;

    @Column(name = "front_document_id", nullable = false, updatable = false)
    private UUID frontDocumentId;

    @Column(name = "back_document_id", updatable = false)
    private UUID backDocumentId;

    @Column(name = "consent_version", nullable = false, updatable = false, length = 32)
    private String consentVersion;

    @Column(name = "consented_at", nullable = false, updatable = false)
    private Instant consentedAt;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "decided_by")
    private UUID decidedBy;

    @Column(name = "rejection_reason", length = REASON_MAX_LENGTH)
    private String rejectionReason;

    @Column(name = "documents_purged_at")
    private Instant documentsPurgedAt;

    protected IdentityVerification() {}

    public IdentityVerification(
            UUID userId, UUID frontDocumentId, UUID backDocumentId, String consentVersion, Instant now) {
        this.userId = Objects.requireNonNull(userId, "userId");
        this.frontDocumentId = Objects.requireNonNull(frontDocumentId, "frontDocumentId");
        this.backDocumentId = backDocumentId;
        this.consentVersion = Objects.requireNonNull(consentVersion, "consentVersion");
        this.consentedAt = now;
        this.status = Status.PENDING;
    }

    public void approve(UUID reviewer, Instant now) {
        decide(Status.APPROVED, reviewer, null, now);
    }

    public void reject(UUID reviewer, String reason, Instant now) {
        String stripped = reason == null ? "" : reason.strip();
        if (stripped.length() < 3 || stripped.length() > REASON_MAX_LENGTH) {
            throw new IllegalArgumentException("Motif de 3 à 300 caractères");
        }
        decide(Status.REJECTED, reviewer, stripped, now);
    }

    private void decide(Status decision, UUID reviewer, String reason, Instant now) {
        if (status != Status.PENDING) {
            throw new BusinessException(ModerationErrorCode.VERIFICATION_ALREADY_DECIDED, "Demande déjà traitée");
        }
        this.status = decision;
        this.decidedBy = Objects.requireNonNull(reviewer, "reviewer");
        this.rejectionReason = reason;
        this.decidedAt = now;
    }

    public void markDocumentsPurged(Instant now) {
        this.documentsPurgedAt = now;
    }

    public List<UUID> documentIds() {
        List<UUID> ids = new ArrayList<>();
        ids.add(frontDocumentId);
        if (backDocumentId != null) {
            ids.add(backDocumentId);
        }
        return ids;
    }

    public UUID getUserId() {
        return userId;
    }

    public Status getStatus() {
        return status;
    }

    public UUID getFrontDocumentId() {
        return frontDocumentId;
    }

    public UUID getBackDocumentId() {
        return backDocumentId;
    }

    public String getConsentVersion() {
        return consentVersion;
    }

    public Instant getConsentedAt() {
        return consentedAt;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public UUID getDecidedBy() {
        return decidedBy;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }

    public Instant getDocumentsPurgedAt() {
        return documentsPurgedAt;
    }
}
