package tg.agriconnect.marketplace;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tg.agriconnect.catalog.CatalogLookup;
import tg.agriconnect.catalog.CatalogLookup.ProductRef;
import tg.agriconnect.common.error.BusinessException;
import tg.agriconnect.marketplace.application.ListingService;
import tg.agriconnect.marketplace.application.PurchaseRequestService;
import tg.agriconnect.marketplace.application.PurchaseRequestView;
import tg.agriconnect.marketplace.domain.Listing;
import tg.agriconnect.marketplace.domain.ListingStatus;
import tg.agriconnect.marketplace.domain.ListingStatusChange;
import tg.agriconnect.marketplace.domain.MarketplaceErrorCode;
import tg.agriconnect.marketplace.domain.PurchaseRequestKind;
import tg.agriconnect.marketplace.infrastructure.ListingRepository;
import tg.agriconnect.marketplace.infrastructure.ListingStatusChangeRepository;
import tg.agriconnect.marketplace.infrastructure.PurchaseRequestRepository;
import tg.agriconnect.notification.NotificationRequested;
import tg.agriconnect.notification.NotificationSubject;
import tg.agriconnect.notification.NotificationType;

/**
 * API publique du marketplace pour la modération (ADR 0012) : contenus signalables, résumé pour
 * l'équipe, retrait d'une annonce.
 */
@Service
public class MarketplaceModeration {

    /**
     * Contenu signalé tel que l'équipe le voit.
     *
     * @param ownerId vendeur de l'annonce ou acheteur du besoin
     */
    public record ContentFacts(UUID id, UUID ownerId, String productCode, String status, String text) {}

    private final ListingService listingService;
    private final PurchaseRequestService requestService;
    private final ListingRepository listings;
    private final ListingStatusChangeRepository history;
    private final PurchaseRequestRepository requests;
    private final CatalogLookup catalog;
    private final ApplicationEventPublisher events;

    MarketplaceModeration(
            ListingService listingService,
            PurchaseRequestService requestService,
            ListingRepository listings,
            ListingStatusChangeRepository history,
            PurchaseRequestRepository requests,
            CatalogLookup catalog,
            ApplicationEventPublisher events) {
        this.listingService = listingService;
        this.requestService = requestService;
        this.listings = listings;
        this.history = history;
        this.requests = requests;
        this.catalog = catalog;
        this.events = events;
    }

    /** Vendeur d'une annonce visible de {@code reporter} ({@code 404 LISTING_NOT_FOUND} sinon). */
    @Transactional(readOnly = true)
    public UUID listingOwnerFor(UUID reporter, UUID listingId) {
        return listingService.view(Optional.of(reporter), listingId).seller().id();
    }

    /**
     * Acheteur d'un besoin ouvert visible de {@code reporter} ({@code 404 PURCHASE_REQUEST_NOT_FOUND}
     * sinon, ou si c'est une demande ciblée).
     */
    @Transactional(readOnly = true)
    public UUID openNeedOwnerFor(UUID reporter, boolean canRespond, UUID requestId) {
        PurchaseRequestView view = requestService.view(reporter, canRespond, requestId);
        if (view.kind() != PurchaseRequestKind.OPEN) {
            throw new BusinessException(MarketplaceErrorCode.PURCHASE_REQUEST_NOT_FOUND, "Besoin introuvable");
        }
        return view.buyer().id();
    }

    @Transactional(readOnly = true)
    public Optional<ContentFacts> listing(UUID listingId) {
        return listings.findById(listingId)
                .map(listing -> new ContentFacts(
                        listing.getId(),
                        listing.getSellerId(),
                        productCode(listing.getProductId()),
                        listing.isDeleted()
                                ? ListingStatusChange.DELETED
                                : listing.getStatus().name(),
                        listing.getDescription()));
    }

    @Transactional(readOnly = true)
    public Optional<ContentFacts> purchaseRequest(UUID requestId) {
        return requests.findById(requestId)
                .map(request -> new ContentFacts(
                        request.getId(),
                        request.getBuyerId(),
                        productCode(request.getProductId()),
                        request.getStatus().name(),
                        request.getMessage()));
    }

    /**
     * Retire l'annonce (statut {@code REMOVED}, définitif) et notifie le vendeur.
     *
     * @throws BusinessException {@code LISTING_NOT_FOUND}, {@code LISTING_STATUS_CONFLICT} si déjà
     *     retirée
     */
    @Transactional
    public void removeListing(UUID listingId, String reason, UUID moderator) {
        Listing listing = listings.findById(listingId)
                .orElseThrow(
                        () -> new BusinessException(MarketplaceErrorCode.LISTING_NOT_FOUND, "Annonce introuvable"));
        ListingStatus from = listing.remove(reason);
        listings.saveAndFlush(listing);
        history.save(ListingStatusChange.of(listing.getId(), from, ListingStatus.REMOVED, moderator, Instant.now()));
        events.publishEvent(new NotificationRequested(
                listing.getSellerId(),
                NotificationType.LISTING_REMOVED,
                NotificationSubject.LISTING,
                listing.getId(),
                productCode(listing.getProductId()),
                null));
    }

    private String productCode(UUID productId) {
        ProductRef product = catalog.productsById(Set.of(productId)).get(productId);
        return product != null ? product.code() : null;
    }
}
