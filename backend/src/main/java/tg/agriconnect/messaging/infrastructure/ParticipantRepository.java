package tg.agriconnect.messaging.infrastructure;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import tg.agriconnect.messaging.domain.Participant;

public interface ParticipantRepository extends JpaRepository<Participant, Participant.Key> {

    @Query("SELECT p FROM Participant p WHERE p.key.userId = :userId AND p.key.conversationId IN :ids")
    List<Participant> findForUser(UUID userId, Collection<UUID> ids);

    /** Accusé de lecture ; ne recule jamais. */
    @Modifying
    @Query("UPDATE Participant p SET p.lastReadAt = :at WHERE p.key.conversationId = :conversationId"
            + " AND p.key.userId = :userId AND (p.lastReadAt IS NULL OR p.lastReadAt < :at)")
    int markRead(UUID conversationId, UUID userId, Instant at);
}
