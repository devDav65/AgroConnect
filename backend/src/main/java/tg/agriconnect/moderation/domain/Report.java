package tg.agriconnect.moderation.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import tg.agriconnect.common.domain.BaseEntity;
import tg.agriconnect.common.error.BusinessException;

/** Signalement d'un contenu ou d'un compte (ADR 0012, décision 2). */
@Entity
@Table(name = "reports")
public class Report extends BaseEntity {

    public static final int COMMENT_MAX_LENGTH = 500;

    @Column(name = "reporter_id", nullable = false, updatable = false)
    private UUID reporterId;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false, updatable = false, length = 24)
    private ReportTargetType targetType;

    @Column(name = "target_id", nullable = false, updatable = false)
    private UUID targetId;

    @Column(name = "reported_user_id", nullable = false, updatable = false)
    private UUID reportedUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "reason", nullable = false, updatable = false, length = 16)
    private ReportReason reason;

    @Column(name = "comment", updatable = false, length = COMMENT_MAX_LENGTH)
    private String comment;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private ReportStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "resolution", length = 24)
    private ReportResolution resolution;

    @Column(name = "resolution_note", length = COMMENT_MAX_LENGTH)
    private String resolutionNote;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "resolved_by")
    private UUID resolvedBy;

    protected Report() {}

    public Report(
            UUID reporterId,
            ReportTargetType targetType,
            UUID targetId,
            UUID reportedUserId,
            ReportReason reason,
            String comment) {
        this.reporterId = Objects.requireNonNull(reporterId, "reporterId");
        this.targetType = Objects.requireNonNull(targetType, "targetType");
        this.targetId = Objects.requireNonNull(targetId, "targetId");
        this.reportedUserId = Objects.requireNonNull(reportedUserId, "reportedUserId");
        this.reason = Objects.requireNonNull(reason, "reason");
        if (reporterId.equals(reportedUserId)) {
            throw new BusinessException(ModerationErrorCode.REPORT_TARGET_INVALID, "Son propre contenu");
        }
        String text = comment == null ? null : comment.strip();
        this.comment = text == null || text.isEmpty() ? null : text;
        this.status = ReportStatus.OPEN;
    }

    /** Classement par l'équipe : sans suite ({@code NONE}) ou avec une mesure. */
    public void resolve(ReportResolution decision, String note, UUID moderator, Instant now) {
        if (status != ReportStatus.OPEN) {
            throw new BusinessException(ModerationErrorCode.REPORT_ALREADY_RESOLVED, "Signalement déjà traité");
        }
        this.status = decision == ReportResolution.NONE ? ReportStatus.DISMISSED : ReportStatus.ACTIONED;
        this.resolution = decision;
        this.resolutionNote = note == null || note.isBlank() ? null : note.strip();
        this.resolvedBy = Objects.requireNonNull(moderator, "moderator");
        this.resolvedAt = now;
    }

    public UUID getReporterId() {
        return reporterId;
    }

    public ReportTargetType getTargetType() {
        return targetType;
    }

    public UUID getTargetId() {
        return targetId;
    }

    public UUID getReportedUserId() {
        return reportedUserId;
    }

    public ReportReason getReason() {
        return reason;
    }

    public String getComment() {
        return comment;
    }

    public ReportStatus getStatus() {
        return status;
    }

    public ReportResolution getResolution() {
        return resolution;
    }

    public String getResolutionNote() {
        return resolutionNote;
    }

    public Instant getResolvedAt() {
        return resolvedAt;
    }

    public UUID getResolvedBy() {
        return resolvedBy;
    }
}
