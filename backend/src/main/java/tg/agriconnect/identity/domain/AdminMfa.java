package tg.agriconnect.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import tg.agriconnect.common.domain.BaseEntity;

/**
 * MFA TOTP d'un compte interne (ADR 0005). Le secret est stocké chiffré (AES-256-GCM) : le serveur
 * doit pouvoir le relire pour calculer les codes. Le dernier pas accepté empêche le rejeu d'un code.
 */
@Entity
@Table(name = "admin_mfa")
public class AdminMfa extends BaseEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "secret_ciphertext", nullable = false, updatable = false)
    private byte[] secretCiphertext;

    @Column(name = "enrolled_at", nullable = false, updatable = false)
    private Instant enrolledAt;

    @Column(name = "last_used_step")
    private Long lastUsedStep;

    protected AdminMfa() {}

    public AdminMfa(UUID userId, byte[] secretCiphertext, long enrollmentStep, Instant now) {
        this.userId = Objects.requireNonNull(userId, "userId");
        this.secretCiphertext =
                Objects.requireNonNull(secretCiphertext, "secretCiphertext").clone();
        this.enrolledAt = Objects.requireNonNull(now, "now");
        this.lastUsedStep = enrollmentStep;
    }

    public UUID getUserId() {
        return userId;
    }

    public byte[] getSecretCiphertext() {
        return secretCiphertext.clone();
    }

    public Instant getEnrolledAt() {
        return enrolledAt;
    }

    public Long getLastUsedStep() {
        return lastUsedStep;
    }

    /** Un code n'est accepté que pour un pas postérieur au dernier pas utilisé (anti-rejeu). */
    public boolean acceptsStep(long step) {
        return lastUsedStep == null || step > lastUsedStep;
    }

    public void recordUsedStep(long step) {
        if (!acceptsStep(step)) {
            throw new IllegalStateException("Pas TOTP déjà utilisé");
        }
        this.lastUsedStep = step;
    }

    @Override
    public String toString() {
        return "AdminMfa[userId=" + userId + "]";
    }
}
