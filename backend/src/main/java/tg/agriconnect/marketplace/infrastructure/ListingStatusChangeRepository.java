package tg.agriconnect.marketplace.infrastructure;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import tg.agriconnect.marketplace.domain.ListingStatusChange;

public interface ListingStatusChangeRepository extends JpaRepository<ListingStatusChange, UUID> {

    List<ListingStatusChange> findByListingIdOrderByChangedAtAscIdAsc(UUID listingId);
}
