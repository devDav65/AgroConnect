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

/**
 * Session d'un utilisateur sur un appareil. Elle porte la famille de refresh tokens : la révoquer
 * les invalide tous (déconnexion, réutilisation détectée, changement de mot de passe…).
 */
@Entity
@Table(name = "user_sessions")
public class UserSession extends BaseEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    /** Identifiant d'appareil déclaré par le client (ADR 0004), facultatif. */
    @Column(name = "device_id", updatable = false)
    private UUID deviceId;

    @Column(name = "device_name", length = Limits.DEVICE_NAME_MAX)
    private String deviceName;

    @Column(name = "user_agent", length = Limits.USER_AGENT_MAX)
    private String userAgent;

    @JdbcTypeCode(SqlTypes.INET)
    @Column(name = "ip_address")
    private InetAddress ipAddress;

    @Column(name = "last_used_at", nullable = false)
    private Instant lastUsedAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "revoke_reason", length = 32)
    private SessionRevocationReason revokeReason;

    protected UserSession() {}

    public static UserSession open(
            UUID userId, UUID deviceId, String deviceName, String userAgent, InetAddress ipAddress, Instant now) {
        UserSession session = new UserSession();
        session.userId = Objects.requireNonNull(userId, "userId");
        session.deviceId = deviceId;
        session.deviceName = Limits.truncate(blankToNull(deviceName), Limits.DEVICE_NAME_MAX);
        session.userAgent = Limits.truncate(blankToNull(userAgent), Limits.USER_AGENT_MAX);
        session.ipAddress = ipAddress;
        session.lastUsedAt = Objects.requireNonNull(now, "now");
        return session;
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getDeviceId() {
        return deviceId;
    }

    /** Même appareil que celui de la connexion : les deux identifiants sont renseignés et égaux. */
    public boolean isSameDevice(UUID otherDeviceId) {
        return deviceId != null && deviceId.equals(otherDeviceId);
    }

    public String getDeviceName() {
        return deviceName;
    }

    public String getUserAgent() {
        return userAgent;
    }

    public InetAddress getIpAddress() {
        return ipAddress;
    }

    public Instant getLastUsedAt() {
        return lastUsedAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public SessionRevocationReason getRevokeReason() {
        return revokeReason;
    }

    public boolean isActive() {
        return revokedAt == null;
    }

    /** Utilisation de la session (rafraîchissement des jetons) depuis {@code ipAddress}. */
    public void touch(InetAddress ipAddress, Instant now) {
        this.ipAddress = ipAddress;
        this.lastUsedAt = Objects.requireNonNull(now, "now");
    }

    /** Révoque la session. Sans effet si elle l'est déjà : le premier motif est conservé. */
    public void revoke(SessionRevocationReason reason, Instant now) {
        if (revokedAt == null) {
            this.revokeReason = Objects.requireNonNull(reason, "reason");
            this.revokedAt = Objects.requireNonNull(now, "now");
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
