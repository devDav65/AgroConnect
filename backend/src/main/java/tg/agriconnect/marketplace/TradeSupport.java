package tg.agriconnect.marketplace;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tg.agriconnect.marketplace.application.ListingService;
import tg.agriconnect.marketplace.application.PurchaseRequestService;
import tg.agriconnect.marketplace.domain.Listing;
import tg.agriconnect.marketplace.domain.PurchaseRequest;
import tg.agriconnect.marketplace.domain.PurchaseRequestKind;
import tg.agriconnect.marketplace.domain.PurchaseRequestStatus;

/**
 * API publique du module marketplace pour le module trade (ADR 0010) : faits sur une demande
 * d'achat et une annonce, réservation et restitution du stock. Les erreurs de visibilité et de
 * disponibilité sont levées ici (codes du module marketplace) ; les règles de négociation restent
 * dans trade.
 */
@Service
public class TradeSupport {

    private final PurchaseRequestService requests;
    private final ListingService listings;

    TradeSupport(PurchaseRequestService requests, ListingService listings) {
        this.requests = requests;
        this.listings = listings;
    }

    /**
     * Demande vue par {@code viewer}.
     *
     * @param openForOffers demande ciblée acceptée, ou besoin ouvert non échu
     * @param sellerId vendeur ciblé (absent pour un besoin ouvert)
     */
    public record RequestFacts(
            UUID id,
            boolean targeted,
            boolean openForOffers,
            UUID buyerId,
            UUID sellerId,
            UUID listingId,
            UUID productId) {}

    public record ListingFacts(UUID id, UUID sellerId, UUID productId, String unitCode) {}

    /** {@code 404 PURCHASE_REQUEST_NOT_FOUND} si la demande n'est pas visible de {@code viewer}. */
    public RequestFacts purchaseRequest(UUID viewer, UUID id) {
        PurchaseRequest request = requests.forNegotiation(viewer, id);
        boolean targeted = request.getKind() == PurchaseRequestKind.TARGETED;
        boolean open = targeted
                ? request.getStatus() == PurchaseRequestStatus.ACCEPTED
                : request.getStatus() == PurchaseRequestStatus.OPEN
                        && request.getExpiresAt().isAfter(Instant.now());
        return new RequestFacts(
                request.getId(),
                targeted,
                open,
                request.getBuyerId(),
                request.getSellerId(),
                request.getListingId(),
                request.getProductId());
    }

    /** {@code 404 LISTING_NOT_FOUND} ou {@code 409 LISTING_UNAVAILABLE} si elle n'est plus publiée. */
    public ListingFacts availableListing(UUID id) {
        Listing listing = listings.available(id);
        return new ListingFacts(listing.getId(), listing.getSellerId(), listing.getProductId(), listing.getUnitCode());
    }

    /** {@code 409 STOCK_INSUFFICIENT} ou {@code LISTING_UNAVAILABLE} ; dans la transaction de l'appelant. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void reserve(UUID listingId, BigDecimal quantity, UUID actor) {
        listings.reserve(listingId, quantity, actor);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void release(UUID listingId, BigDecimal quantity, UUID actor) {
        listings.release(listingId, quantity, actor);
    }
}
