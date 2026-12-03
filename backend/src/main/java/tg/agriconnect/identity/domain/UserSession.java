package tg.agriconnect.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.net.InetAddress;
import java.time.Duration;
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

    @Enumerated(EnumType.STRING)
    @Column(name = "session_type", nullable = false, updatable = false, length = 8)
    private SessionType sessionType;

    /** Fin absolue de la session (sessions admin, ADR 0005) ; {@code null} = pas de limite absolue. */
    @Column(name = "absolute_expires_at", updatable = false)
    private Instant absoluteExpiresAt;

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
        session.sessionType = SessionType.USER;
        session.deviceId = deviceId;
        session.deviceName = Limits.truncate(blankToNull(deviceName), Limits.DEVICE_NAME_MAX);
        session.userAgent = Limits.truncate(blankToNull(userAgent), Limits.USER_AGENT_MAX);
        session.ipAddress = ipAddress;
        session.lastUsedAt = Objects.requireNonNull(now, "now");
        return session;
    }

    /** Session du back-office : durée absolue {@code absoluteTtl}, sans identifiant d'appareil. */
    public static UserSession openAdmin(
            UUID userId, String userAgent, InetAddress ipAddress, Duration absoluteTtl, Instant now) {
        UserSession session = open(userId, null, "Back-office", userAgent, ipAddress, now);
        session.sessionType = SessionType.ADMIN;
        session.absoluteExpiresAt = now.plus(absoluteTtl);
        return session;
    }

    public SessionType getSessionType() {
        return sessionType;
    }

    public boolean isAdmin() {
        return sessionType == SessionType.ADMIN;
    }

    public Instant getAbsoluteExpiresAt() {
        return absoluteExpiresAt;
    }

    /**
     * Session terminée sans révocation : durée absolue atteinte, ou inactive depuis plus de {@code
     * idleTimeout} ({@code null} = pas de limite d'inactivité).
     */
    public boolean isExpired(Instant now, Duration idleTimeout) {
        boolean absolute = absoluteExpiresAt != null && !now.isBefore(absoluteExpiresAt);
        boolean idle = idleTimeout != null && now.isAfter(lastUsedAt.plus(idleTimeout));
        return absolute || idle;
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
