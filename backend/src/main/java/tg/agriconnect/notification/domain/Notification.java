package tg.agriconnect.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import tg.agriconnect.common.domain.BaseEntity;
import tg.agriconnect.common.domain.UuidV7;
import tg.agriconnect.notification.NotificationRequested;
import tg.agriconnect.notification.NotificationSubject;
import tg.agriconnect.notification.NotificationType;

/** Notification in-app d'un destinataire ; regroupe les messages non lus d'une conversation. */
@Entity
@Table(name = "notifications")
public class Notification extends BaseEntity {

    @Column(name = "recipient_id", nullable = false, updatable = false)
    private UUID recipientId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 40, updatable = false)
    private NotificationType type;

    @Enumerated(EnumType.STRING)
    @Column(name = "subject_type", nullable = false, length = 24, updatable = false)
    private NotificationSubject subjectType;

    @Column(name = "subject_id", nullable = false, updatable = false)
    private UUID subjectId;

    @Column(name = "product_code", length = 64)
    private String productCode;

    @Column(name = "actor_name", length = 100)
    private String actorName;

    @Column(name = "occurrences", nullable = false)
    private int occurrences;

    @Column(name = "read_at")
    private Instant readAt;

    protected Notification() {}

    public Notification(NotificationRequested event) {
        super(UuidV7.randomUuid());
        this.recipientId = event.recipientId();
        this.type = event.type();
        this.subjectType = event.subjectType();
        this.subjectId = event.subjectId();
        this.productCode = event.productCode();
        this.actorName = event.actorName();
        this.occurrences = 1;
    }

    /** Un événement de plus du même sujet (message dans la même conversation). */
    public void repeat(NotificationRequested event) {
        occurrences++;
        actorName = event.actorName();
    }

    /** Lue ; sans effet si déjà lue. */
    public void markRead(Instant now) {
        if (readAt == null) {
            readAt = now;
        }
    }

    public UUID getRecipientId() {
        return recipientId;
    }

    public NotificationType getType() {
        return type;
    }

    public NotificationSubject getSubjectType() {
        return subjectType;
    }

    public UUID getSubjectId() {
        return subjectId;
    }

    public String getProductCode() {
        return productCode;
    }

    public String getActorName() {
        return actorName;
    }

    public int getOccurrences() {
        return occurrences;
    }

    public Instant getReadAt() {
        return readAt;
    }
}
