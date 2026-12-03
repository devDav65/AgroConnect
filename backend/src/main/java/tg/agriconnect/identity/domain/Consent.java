package tg.agriconnect.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.net.InetAddress;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import tg.agriconnect.common.domain.BaseEntity;

/** Consentement explicite et traçable : quoi, quelle version du document, quand, depuis quelle IP. */
@Entity
@Table(name = "consents")
public class Consent extends BaseEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "consent_type", nullable = false, updatable = false, length = 48)
    private ConsentType type;

    @Column(name = "document_version", nullable = false, updatable = false, length = 32)
    private String documentVersion;

    @Column(name = "granted_at", nullable = false, updatable = false)
    private Instant grantedAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @JdbcTypeCode(SqlTypes.INET)
    @Column(name = "ip_address", updatable = false)
    private InetAddress ipAddress;

    protected Consent() {}

    public Consent(UUID userId, ConsentType type, String documentVersion, InetAddress ipAddress, Instant now) {
        this.userId = Objects.requireNonNull(userId, "userId");
        this.type = Objects.requireNonNull(type, "type");
        this.documentVersion = Objects.requireNonNull(documentVersion, "documentVersion");
        this.ipAddress = ipAddress;
        this.grantedAt = Objects.requireNonNull(now, "now");
    }

    public UUID getUserId() {
        return userId;
    }

    public ConsentType getType() {
        return type;
    }

    public String getDocumentVersion() {
        return documentVersion;
    }

    public Instant getGrantedAt() {
        return grantedAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public InetAddress getIpAddress() {
        return ipAddress;
    }

    public boolean isActive() {
        return revokedAt == null;
    }
}
