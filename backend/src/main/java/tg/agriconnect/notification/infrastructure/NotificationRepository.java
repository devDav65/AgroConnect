package tg.agriconnect.notification.infrastructure;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import tg.agriconnect.notification.NotificationType;
import tg.agriconnect.notification.domain.Notification;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    Page<Notification> findByRecipientIdOrderByUpdatedAtDesc(UUID recipientId, Pageable pageable);

    Page<Notification> findByRecipientIdAndReadAtIsNullOrderByUpdatedAtDesc(UUID recipientId, Pageable pageable);

    long countByRecipientIdAndReadAtIsNull(UUID recipientId);

    Optional<Notification> findByRecipientIdAndTypeAndSubjectIdAndReadAtIsNull(
            UUID recipientId, NotificationType type, UUID subjectId);

    @Modifying
    @Query(
            "UPDATE Notification n SET n.readAt = :now, n.version = n.version + 1 WHERE n.recipientId = :recipientId AND n.readAt IS NULL")
    int markAllRead(UUID recipientId, Instant now);

    @Modifying
    @Query("DELETE FROM Notification n WHERE n.createdAt < :before")
    int deleteCreatedBefore(Instant before);
}
