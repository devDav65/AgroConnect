package tg.agriconnect.notification.application;

import java.time.Instant;
import java.util.UUID;
import tg.agriconnect.notification.NotificationSubject;
import tg.agriconnect.notification.NotificationType;

/** Notification vue par son destinataire. */
public record NotificationView(
        UUID id,
        NotificationType type,
        NotificationSubject subjectType,
        UUID subjectId,
        String productCode,
        String actorName,
        int occurrences,
        boolean read,
        Instant createdAt,
        Instant updatedAt) {}
