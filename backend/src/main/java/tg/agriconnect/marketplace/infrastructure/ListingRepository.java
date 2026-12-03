package tg.agriconnect.marketplace.infrastructure;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import tg.agriconnect.marketplace.domain.Listing;
import tg.agriconnect.marketplace.domain.ListingStatus;

public interface ListingRepository extends JpaRepository<Listing, UUID> {

    /** Annonce verrouillée jusqu'à la fin de la transaction (réservation du stock). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT l FROM Listing l WHERE l.id = :id")
    Optional<Listing> findForUpdate(UUID id);

    Page<Listing> findBySellerIdAndDeletedAtIsNull(UUID sellerId, Pageable pageable);

    Page<Listing> findBySellerIdAndStatusAndDeletedAtIsNull(UUID sellerId, ListingStatus status, Pageable pageable);

    List<Listing> findTop200ByStatusInAndDeletedAtIsNullAndExpiresAtLessThanEqual(
            Collection<ListingStatus> statuses, Instant now);

    /** Photo déjà attachée à une autre annonce (y compris supprimée). */
    @Query(
            value =
                    "SELECT count(*) > 0 FROM listing_photos WHERE media_id IN (:mediaIds) AND listing_id <> :listingId",
            nativeQuery = true)
    boolean anyPhotoUsedElsewhere(Collection<UUID> mediaIds, UUID listingId);
}
