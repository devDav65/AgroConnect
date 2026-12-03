package tg.agriconnect.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import tg.agriconnect.common.domain.BaseEntity;

/** Code de secours de la MFA (ADR 0005) : empreinte Argon2id, usage unique. */
@Entity
@Table(name = "admin_backup_codes")
public class AdminBackupCode extends BaseEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "code_hash", nullable = false, updatable = false)
    private String codeHash;

    @Column(name = "used_at")
    private Instant usedAt;

    protected AdminBackupCode() {}

    public AdminBackupCode(UUID userId, String codeHash) {
        this.userId = Objects.requireNonNull(userId, "userId");
        this.codeHash = Objects.requireNonNull(codeHash, "codeHash");
    }

    public UUID getUserId() {
        return userId;
    }

    public String getCodeHash() {
        return codeHash;
    }

    public boolean isUsed() {
        return usedAt != null;
    }

    public void markUsed(Instant now) {
        if (usedAt != null) {
            throw new IllegalStateException("Code de secours déjà utilisé");
        }
        this.usedAt = Objects.requireNonNull(now, "now");
    }

    @Override
    public String toString() {
        return "AdminBackupCode[userId=" + userId + "]";
    }
}
