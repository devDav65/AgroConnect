package tg.agriconnect.notification.application;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tg.agriconnect.common.error.BusinessException;
import tg.agriconnect.common.error.CommonErrorCode;
import tg.agriconnect.common.pagination.PageQuery;
import tg.agriconnect.common.pagination.PageResponse;
import tg.agriconnect.notification.NotificationRequested;
import tg.agriconnect.notification.NotificationType;
import tg.agriconnect.notification.domain.Notification;
import tg.agriconnect.notification.infrastructure.NotificationRepository;

/**
 * Notifications in-app (ADR 0011) : création à partir des événements des modules métier, lecture
 * par le seul destinataire, purge après 90 jours.
 */
@Service
public class NotificationService {

    static final Duration RETENTION = Duration.ofDays(90);

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository notifications;

    NotificationService(NotificationRepository notifications) {
        this.notifications = notifications;
    }

    /**
     * Enregistre une notification ; les messages d'une même conversation sont regroupés dans une
     * seule notification non lue.
     */
    @Transactional
    public void record(NotificationRequested event) {
        if (event.type() == NotificationType.MESSAGE_RECEIVED) {
            var unread = notifications.findByRecipientIdAndTypeAndSubjectIdAndReadAtIsNull(
                    event.recipientId(), event.type(), event.subjectId());
            if (unread.isPresent()) {
                unread.get().repeat(event);
                notifications.saveAndFlush(unread.get());
                return;
            }
        }
        // Deux messages simultanés : l'index unique refuse le doublon ; l'événement reste dans le
        // registre et sera rejoué (il regroupera alors avec la notification existante).
        notifications.saveAndFlush(new Notification(event));
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationView> mine(UUID recipient, boolean unreadOnly, PageQuery query) {
        PageRequest pageable = PageRequest.of(query.page(), query.size());
        Page<Notification> page = unreadOnly
                ? notifications.findByRecipientIdAndReadAtIsNullOrderByUpdatedAtDesc(recipient, pageable)
                : notifications.findByRecipientIdOrderByUpdatedAtDesc(recipient, pageable);
        return PageResponse.of(
                page.getContent().stream().map(NotificationService::view).toList(), query, page.getTotalElements());
    }

    @Transactional(readOnly = true)
    public long unreadCount(UUID recipient) {
        return notifications.countByRecipientIdAndReadAtIsNull(recipient);
    }

    /** Notification d'un autre utilisateur → {@code 404}. */
    @Transactional
    public NotificationView markRead(UUID recipient, UUID id) {
        Notification notification = notifications
                .findById(id)
                .filter(found -> found.getRecipientId().equals(recipient))
                .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND, "Notification introuvable"));
        notification.markRead(Instant.now());
        return view(notifications.saveAndFlush(notification));
    }

    @Transactional
    public int markAllRead(UUID recipient) {
        return notifications.markAllRead(recipient, Instant.now());
    }

    /** Purge quotidienne des notifications de plus de 90 jours. */
    @Scheduled(initialDelayString = "PT5M", fixedDelayString = "PT24H")
    @Transactional
    public int purge() {
        int deleted = notifications.deleteCreatedBefore(Instant.now().minus(RETENTION));
        if (deleted > 0) {
            log.info("Notifications purgées : {}", deleted);
        }
        return deleted;
    }

    private static NotificationView view(Notification n) {
        return new NotificationView(
                n.getId(),
                n.getType(),
                n.getSubjectType(),
                n.getSubjectId(),
                n.getProductCode(),
                n.getActorName(),
                n.getOccurrences(),
                n.getReadAt() != null,
                n.getCreatedAt(),
                n.getUpdatedAt());
    }
}
