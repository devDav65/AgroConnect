package tg.agriconnect.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import tg.agriconnect.common.domain.BaseEntity;
import tg.agriconnect.common.domain.UuidV7;
import tg.agriconnect.notification.PushPlatform;

/** Appareil d'une session qui reçoit les push (ADR 0013, décision 6). */
@Entity
@Table(name = "push_devices")
public class PushDevice extends BaseEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "session_id", nullable = false, updatable = false)
    private UUID sessionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "platform", nullable = false, length = 16)
    private PushPlatform platform;

    @Column(name = "token", nullable = false, length = 512)
    private String token;

    @Column(name = "last_seen_at", nullable = false)
    private Instant lastSeenAt;

    protected PushDevice() {}

    public PushDevice(UUID userId, UUID sessionId, PushPlatform platform, String token, Instant now) {
        super(UuidV7.randomUuid());
        this.userId = Objects.requireNonNull(userId, "userId");
        this.sessionId = Objects.requireNonNull(sessionId, "sessionId");
        update(platform, token, now);
    }

    /** Nouveau jeton (rotation par FCM) ou simple signe de vie au démarrage de l'application. */
    public void update(PushPlatform platform, String token, Instant now) {
        this.platform = Objects.requireNonNull(platform, "platform");
        this.token = Objects.requireNonNull(token, "token");
        this.lastSeenAt = Objects.requireNonNull(now, "now");
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getSessionId() {
        return sessionId;
    }

    public PushPlatform getPlatform() {
        return platform;
    }

    public String getToken() {
        return token;
    }

    public Instant getLastSeenAt() {
        return lastSeenAt;
    }
}
