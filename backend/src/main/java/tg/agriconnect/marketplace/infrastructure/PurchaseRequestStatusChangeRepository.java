package tg.agriconnect.marketplace.infrastructure;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import tg.agriconnect.marketplace.domain.PurchaseRequestStatusChange;

public interface PurchaseRequestStatusChangeRepository extends JpaRepository<PurchaseRequestStatusChange, UUID> {

    List<PurchaseRequestStatusChange> findByPurchaseRequestIdOrderByChangedAt(UUID purchaseRequestId);
}
