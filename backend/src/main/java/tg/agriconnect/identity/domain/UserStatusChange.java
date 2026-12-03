package tg.agriconnect.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import tg.agriconnect.common.domain.BaseEntity;

/** Changement de statut d'un compte (suspension, réactivation), avec motif obligatoire. */
@Entity
@Table(name = "user_status_history")
public class UserStatusChange extends BaseEntity {

    public static final int REASON_MIN = 3;
    public static final int REASON_MAX = 500;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", nullable = false, updatable = false, length = 16)
    private AccountStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false, updatable = false, length = 16)
    private AccountStatus toStatus;

    @Column(name = "reason", nullable = false, updatable = false, length = REASON_MAX)
    private String reason;

    @Column(name = "changed_by", updatable = false)
    private UUID changedBy;

    @Column(name = "changed_at", nullable = false, updatable = false)
    private Instant changedAt;

    protected UserStatusChange() {}

    public UserStatusChange(
            UUID userId, AccountStatus fromStatus, AccountStatus toStatus, String reason, UUID changedBy, Instant now) {
        this.userId = Objects.requireNonNull(userId, "userId");
        this.fromStatus = Objects.requireNonNull(fromStatus, "fromStatus");
        this.toStatus = Objects.requireNonNull(toStatus, "toStatus");
        String trimmed = reason == null ? "" : reason.strip();
        if (trimmed.length() < REASON_MIN || trimmed.length() > REASON_MAX) {
            throw new IllegalArgumentException("Motif : " + REASON_MIN + " à " + REASON_MAX + " caractères");
        }
        this.reason = trimmed;
        this.changedBy = changedBy;
        this.changedAt = Objects.requireNonNull(now, "now");
    }

    public UUID getUserId() {
        return userId;
    }

    public AccountStatus getFromStatus() {
        return fromStatus;
    }

    public AccountStatus getToStatus() {
        return toStatus;
    }

    public String getReason() {
        return reason;
    }

    public UUID getChangedBy() {
        return changedBy;
    }

    public Instant getChangedAt() {
        return changedAt;
    }
}
