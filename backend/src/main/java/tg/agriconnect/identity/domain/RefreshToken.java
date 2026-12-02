package tg.agriconnect.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;
import tg.agriconnect.common.domain.BaseEntity;

/**
 * Refresh token d'une session : seule l'empreinte SHA-256 (hexadécimal) est stockée. Chaque jeton
 * ne s'échange qu'une fois (rotation) ; s'il revient après usage, c'est une réutilisation (ADR 0003).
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

    /** Marque le jeton comme échangé. Un second appel est une erreur de programmation. */
    public void markUsed(Instant now) {
        if (usedAt != null) {
            throw new IllegalStateException("Refresh token déjà utilisé");
        }
        this.usedAt = Objects.requireNonNull(now, "now");
    }

    @Override
    public String toString() {
        return "RefreshToken[id=" + getId() + ", sessionId=" + sessionId + "]";
    }
}
