package tg.agriconnect.messaging.infrastructure;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import tg.agriconnect.messaging.domain.Conversation;

public interface ConversationRepository extends JpaRepository<Conversation, UUID> {

    Optional<Conversation> findByPurchaseRequestIdAndSellerId(UUID purchaseRequestId, UUID sellerId);

    /** Conversations de l'utilisateur, les plus récemment actives d'abord (sans message : à la fin). */
    @Query(
            value = "SELECT c FROM Conversation c WHERE (c.buyerId = :userId OR c.sellerId = :userId)"
                    + " AND (:purchaseRequestId IS NULL OR c.purchaseRequestId = :purchaseRequestId)"
                    + " ORDER BY c.lastMessageAt DESC NULLS LAST, c.createdAt DESC",
            countQuery = "SELECT count(c) FROM Conversation c WHERE (c.buyerId = :userId OR c.sellerId = :userId)"
                    + " AND (:purchaseRequestId IS NULL OR c.purchaseRequestId = :purchaseRequestId)")
    Page<Conversation> findForParticipant(UUID userId, UUID purchaseRequestId, Pageable pageable);

    /** Date du dernier message, sans verrou optimiste (envois simultanés des deux parties). */
    @Modifying
    @Query("UPDATE Conversation c SET c.lastMessageAt = :at WHERE c.id = :id"
            + " AND (c.lastMessageAt IS NULL OR c.lastMessageAt < :at)")
    int touch(UUID id, Instant at);
}
