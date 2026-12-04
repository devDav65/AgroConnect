package tg.agriconnect.trade.infrastructure;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import tg.agriconnect.trade.domain.Negotiation;
import tg.agriconnect.trade.domain.NegotiationStatus;

public interface NegotiationRepository extends JpaRepository<Negotiation, UUID> {

    boolean existsByPurchaseRequestIdAndListingId(UUID purchaseRequestId, UUID listingId);

    boolean existsByPurchaseRequestIdAndSellerId(UUID purchaseRequestId, UUID sellerId);

    /** Négociations où l'utilisateur est acheteur ou vendeur, filtres facultatifs. */
    @Query("SELECT n FROM Negotiation n WHERE (n.buyerId = :userId OR n.sellerId = :userId)"
            + " AND (:status IS NULL OR n.status = :status)"
            + " AND (:purchaseRequestId IS NULL OR n.purchaseRequestId = :purchaseRequestId)")
    Page<Negotiation> findForParty(UUID userId, NegotiationStatus status, UUID purchaseRequestId, Pageable pageable);

    List<Negotiation> findTop200ByStatusAndExpiresAtLessThanEqual(NegotiationStatus status, Instant now);
}
