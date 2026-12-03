package tg.agriconnect.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;
import tg.agriconnect.common.domain.BaseEntity;

/**
 * Refresh token d'une session : seule l'empreinte SHA-256 (hexadécimal) est stockée. Chaque jeton
 * ne s'échange qu'une fois (rotation) et pointe alors vers son successeur. S'il revient après usage,
 * c'est une réutilisation (ADR 0003), sauf rejeu toléré pendant la période de grâce (ADR 0004).
 */
@Entity
@Table(name = "refresh_tokens")
public class RefreshToken extends BaseEntity {

    private static final Pattern SHA256_HEX = Pattern.compile("^[0-9a-f]{64}$");

    @Column(name = "session_id", nullable = false, updatable = false)
    private UUID sessionId;

    @Column(name = "token_hash", nullable = false, updatable = false, length = 64)
    private String tokenHash;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "used_at")
    private Instant usedAt;

    /** Successeur émis lors de l'échange de ce jeton. */
    @Column(name = "replaced_by_id")
    private UUID replacedById;

    /** Révoqué par un rejeu toléré (ADR 0004) : il ne peut plus servir. */
    @Column(name = "revoked_at")
    private Instant revokedAt;

    protected RefreshToken() {}

    public RefreshToken(UUID sessionId, String tokenHash, Instant expiresAt) {
        this.sessionId = Objects.requireNonNull(sessionId, "sessionId");
        if (tokenHash == null || !SHA256_HEX.matcher(tokenHash).matches()) {
            throw new IllegalArgumentException("Empreinte SHA-256 hexadécimale attendue");
        }
        this.tokenHash = tokenHash;
        this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt");
    }

    public UUID getSessionId() {
        return sessionId;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getUsedAt() {
        return usedAt;
    }

    public boolean isUsed() {
        return usedAt != null;
    }

    public boolean isExpired(Instant now) {
        return !now.isBefore(expiresAt);
    }

    public UUID getReplacedById() {
        return replacedById;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public boolean isRevoked() {
        return revokedAt != null;
    }

    /** Jeton jamais échangé, non révoqué et non expiré. */
    public boolean isUsable(Instant now) {
        return !isUsed() && !isRevoked() && !isExpired(now);
    }

    /** Jeton échangé il y a {@code gracePeriod} au plus (bornes incluses). */
    public boolean isWithinGracePeriod(Instant now, Duration gracePeriod) {
        return usedAt != null && !now.isAfter(usedAt.plus(gracePeriod));
    }

    /** Échange le jeton contre {@code successor}. Un second appel est une erreur de programmation. */
    public void exchangeFor(RefreshToken successor, Instant now) {
        if (usedAt != null || revokedAt != null) {
            throw new IllegalStateException("Refresh token déjà utilisé ou révoqué");
        }
        this.usedAt = Objects.requireNonNull(now, "now");
        this.replacedById = Objects.requireNonNull(successor, "successor").getId();
    }

    /**
     * Rejeu toléré (ADR 0004) : le jeton, déjà échangé, pointe désormais vers {@code successor}.
     * {@code usedAt} ne change pas : la période de grâce reste comptée depuis la rotation.
     */
    public void rechainTo(RefreshToken successor) {
        if (usedAt == null) {
            throw new IllegalStateException("Refresh token jamais échangé");
        }
        this.replacedById = Objects.requireNonNull(successor, "successor").getId();
    }

    /** Révoque le jeton (successeur remplacé par un rejeu toléré). Sans effet s'il l'est déjà. */
    public void revoke(Instant now) {
        if (revokedAt == null) {
            this.revokedAt = Objects.requireNonNull(now, "now");
        }
    }

    @Override
    public String toString() {
        return "RefreshToken[id=" + getId() + ", sessionId=" + sessionId + "]";
    }
}
