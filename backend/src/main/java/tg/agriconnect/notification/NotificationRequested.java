package tg.agriconnect.notification;

import java.util.UUID;

/**
 * Événement publié par un module métier pour notifier un utilisateur (ADR 0011). Traité après le
 * commit par le module notification ; {@code productCode} et {@code actorName} sont fournis par
 * l'émetteur (nom affiché de l'autre partie, jamais son numéro).
 */
public record NotificationRequested(
        UUID recipientId,
        NotificationType type,
        NotificationSubject subjectType,
        UUID subjectId,
        String productCode,
        String actorName) {}
