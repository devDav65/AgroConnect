package tg.agriconnect.marketplace.infrastructure;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import tg.agriconnect.marketplace.domain.PurchaseRequest;
import tg.agriconnect.marketplace.domain.PurchaseRequestKind;
import tg.agriconnect.marketplace.domain.PurchaseRequestStatus;

public interface PurchaseRequestRepository extends JpaRepository<PurchaseRequest, UUID> {

    Page<PurchaseRequest> findByBuyerId(UUID buyerId, Pageable pageable);

    Page<PurchaseRequest> findByBuyerIdAndStatus(UUID buyerId, PurchaseRequestStatus status, Pageable pageable);

    Page<PurchaseRequest> findBySellerIdAndKind(UUID sellerId, PurchaseRequestKind kind, Pageable pageable);

    Page<PurchaseRequest> findBySellerIdAndKindAndStatus(
            UUID sellerId, PurchaseRequestKind kind, PurchaseRequestStatus status, Pageable pageable);

    boolean existsByBuyerIdAndListingIdAndStatus(UUID buyerId, UUID listingId, PurchaseRequestStatus status);

    List<PurchaseRequest> findTop200ByStatusInAndExpiresAtLessThanEqual(
            Collection<PurchaseRequestStatus> statuses, Instant now);
}
