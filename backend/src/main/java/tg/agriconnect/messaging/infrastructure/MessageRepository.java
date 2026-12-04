package tg.agriconnect.messaging.infrastructure;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import tg.agriconnect.messaging.domain.Message;

public interface MessageRepository extends JpaRepository<Message, UUID> {

    /** Messages d'une conversation, les plus récents d'abord. */
    Page<Message> findByConversationIdOrderByCreatedAtDesc(UUID conversationId, Pageable pageable);

    /** Dernier message de chaque conversation (une requête pour une page de conversations). */
    @Query("SELECT m FROM Message m WHERE m.conversationId IN :ids AND m.createdAt ="
            + " (SELECT max(m2.createdAt) FROM Message m2 WHERE m2.conversationId = m.conversationId)")
    List<Message> findLastOf(Collection<UUID> ids);

    /** Nombre de messages non lus par conversation : [conversationId, count]. */
    @Query("SELECT m.conversationId, count(m) FROM Message m, Participant p"
            + " WHERE p.key.conversationId = m.conversationId AND p.key.userId = :userId"
            + " AND m.conversationId IN :ids AND m.authorId <> :userId AND m.deletedAt IS NULL AND m.hiddenAt IS NULL"
            + " AND (p.lastReadAt IS NULL OR m.createdAt > p.lastReadAt)"
            + " GROUP BY m.conversationId")
    List<Object[]> countUnread(UUID userId, Collection<UUID> ids);

    /** Messages qui précèdent un message signalé, les plus récents d'abord (modération). */
    List<Message> findByConversationIdAndCreatedAtBeforeOrderByCreatedAtDesc(
            UUID conversationId, Instant before, Pageable pageable);

    /** Dernière date d'un message de la conversation (pour l'accusé de lecture). */
    @Query("SELECT max(m.createdAt) FROM Message m WHERE m.conversationId = :conversationId")
    Instant lastAt(UUID conversationId);
}
