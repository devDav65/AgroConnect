package tg.agriconnect.marketplace.application;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.PrecisionModel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tg.agriconnect.catalog.CatalogLookup;
import tg.agriconnect.catalog.CatalogLookup.ProductRef;
import tg.agriconnect.catalog.CatalogLookup.UnitRef;
import tg.agriconnect.common.error.BusinessException;
import tg.agriconnect.common.error.CommonErrorCode;
import tg.agriconnect.common.pagination.PageQuery;
import tg.agriconnect.common.pagination.PageResponse;
import tg.agriconnect.common.ratelimit.RateLimitPolicy;
import tg.agriconnect.common.ratelimit.RateLimiter;
import tg.agriconnect.identity.PublicProfiles;
import tg.agriconnect.identity.PublicProfiles.PublicProfile;
import tg.agriconnect.marketplace.application.ListingDraft.GeoPoint;
import tg.agriconnect.marketplace.domain.Listing;
import tg.agriconnect.marketplace.domain.ListingStatus;
import tg.agriconnect.marketplace.domain.ListingStatusChange;
import tg.agriconnect.marketplace.domain.ListingTerms;
import tg.agriconnect.marketplace.domain.MarketplaceErrorCode;
import tg.agriconnect.marketplace.infrastructure.ListingRepository;
import tg.agriconnect.marketplace.infrastructure.ListingStatusChangeRepository;
import tg.agriconnect.storage.MediaAttachments;
import tg.agriconnect.storage.MediaUrls;

/**
 * Annonces du vendeur : création, modification, statuts, suppression logique ; lecture d'une
 * annonce selon le lecteur (vendeur ou public).
 *
 * <p>Visibilité : une annonce supprimée, ou non publiée et appartenant à un autre, ou d'un vendeur
 * dont le compte n'est plus actif, n'existe pas pour le lecteur ({@code 404}). Une annonce
 * publiée d'un autre est visible mais non modifiable ({@code 403}).
 */
@Service
public class ListingService {

    static final RateLimitPolicy CREATIONS_PER_USER =
            new RateLimitPolicy("listing-create-user", 30, Duration.ofHours(1));

    private static final Logger log = LoggerFactory.getLogger(ListingService.class);
    private static final GeometryFactory WGS84 = new GeometryFactory(new PrecisionModel(), 4326);
    private static final Map<String, String> MY_SORTS =
            Map.of("createdAt", "createdAt", "updatedAt", "updatedAt", "priceXof", "priceXof");

    private final ListingRepository listings;
    private final ListingStatusChangeRepository history;
    private final CatalogLookup catalog;
    private final MediaAttachments media;
    private final PublicProfiles profiles;
    private final RateLimiter rateLimiter;

    ListingService(
            ListingRepository listings,
            ListingStatusChangeRepository history,
            CatalogLookup catalog,
            MediaAttachments media,
            PublicProfiles profiles,
            RateLimiter rateLimiter) {
        this.listings = listings;
        this.history = history;
        this.catalog = catalog;
        this.media = media;
        this.profiles = profiles;
        this.rateLimiter = rateLimiter;
    }

    @Transactional
    public ListingView create(UUID sellerId, UUID clientId, ListingDraft draft) {
        rateLimiter.consume(CREATIONS_PER_USER, sellerId.toString());
        if (clientId != null && listings.existsById(clientId)) {
            throw new BusinessException(MarketplaceErrorCode.LISTING_ALREADY_EXISTS, "Identifiant déjà utilisé");
        }
        Instant now = Instant.now();
        ListingTerms terms = resolve(sellerId, draft);
        Listing listing = new Listing(clientId, sellerId, terms, now);
        requirePhotosFree(terms.photoIds(), listing.getId());
        listings.saveAndFlush(listing);
        history.save(ListingStatusChange.of(listing.getId(), null, ListingStatus.PUBLISHED, sellerId, now));
        return toView(listing, sellerId, null);
    }

    @Transactional
    public ListingView update(UUID actor, UUID id, long expectedVersion, ListingDraft draft) {
        Listing listing = ownedForChange(actor, id);
        if (!Objects.equals(listing.getVersion(), expectedVersion)) {
            throw new BusinessException(CommonErrorCode.CONFLICT, "Annonce modifiée entre-temps");
        }
        ListingTerms terms = resolve(actor, draft);
        requirePhotosFree(terms.photoIds(), id);
        listing.update(terms, Instant.now());
        listings.saveAndFlush(listing);
        return toView(listing, actor, null);
    }

    @Transactional
    public ListingView pause(UUID actor, UUID id) {
        Listing listing = ownedForChange(actor, id);
        ListingStatus from = listing.pause();
        return recordAndView(listing, from, actor);
    }

    @Transactional
    public ListingView resume(UUID actor, UUID id) {
        Listing listing = ownedForChange(actor, id);
        ListingStatus from = listing.resume(Instant.now());
        return recordAndView(listing, from, actor);
    }

    @Transactional
    public ListingView close(UUID actor, UUID id) {
        Listing listing = ownedForChange(actor, id);
        ListingStatus from = listing.close();
        return recordAndView(listing, from, actor);
    }

    @Transactional
    public void delete(UUID actor, UUID id) {
        Listing listing = ownedForChange(actor, id);
        Instant now = Instant.now();
        listing.markDeleted(now);
        history.save(new ListingStatusChange(id, listing.getStatus().name(), ListingStatusChange.DELETED, actor, now));
    }

    /** Annonce telle que le lecteur a le droit de la voir ({@code viewer} vide : public). */
    @Transactional(readOnly = true)
    public ListingView view(Optional<UUID> viewer, UUID id) {
        Listing listing =
                listings.findById(id).filter(found -> !found.isDeleted()).orElseThrow(ListingService::notFound);
        boolean mine = viewer.map(listing.getSellerId()::equals).orElse(false);
        if (!mine && !publiclyVisible(listing)) {
            throw notFound();
        }
        return toView(listing, viewer.orElse(null), null);
    }

    /**
     * Annonce encore ouverte aux commandes : {@code 404} si elle n'existe pas ou est supprimée,
     * {@code 409 LISTING_UNAVAILABLE} si elle n'est plus publiée ou si son vendeur est suspendu.
     */
    @Transactional(readOnly = true)
    public Listing available(UUID id) {
        Listing listing =
                listings.findById(id).filter(found -> !found.isDeleted()).orElseThrow(ListingService::notFound);
        if (!publiclyVisible(listing)) {
            throw new BusinessException(MarketplaceErrorCode.LISTING_UNAVAILABLE, "Annonce indisponible");
        }
        return listing;
    }

    /** Réserve la quantité d'une commande ; annonce verrouillée jusqu'à la fin de la transaction. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void reserve(UUID listingId, BigDecimal quantity, UUID actor) {
        Listing listing = listings.findForUpdate(listingId)
                .filter(found -> !found.isDeleted())
                .orElseThrow(
                        () -> new BusinessException(MarketplaceErrorCode.LISTING_UNAVAILABLE, "Annonce indisponible"));
        if (!publiclyVisible(listing)) {
            throw new BusinessException(MarketplaceErrorCode.LISTING_UNAVAILABLE, "Annonce indisponible");
        }
        ListingStatus from = listing.reserve(quantity, kgFactor(listing));
        recordIfChanged(listing, from, actor);
    }

    /** Rend la quantité d'une commande annulée (republie une annonce épuisée encore valable). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void release(UUID listingId, BigDecimal quantity, UUID actor) {
        listings.findForUpdate(listingId).ifPresent(listing -> {
            ListingStatus from = listing.release(quantity, kgFactor(listing), Instant.now());
            recordIfChanged(listing, from, actor);
        });
    }

    private BigDecimal kgFactor(Listing listing) {
        return catalog.activeUnit(listing.getUnitCode()).map(UnitRef::kgFactor).orElse(null);
    }

    private void recordIfChanged(Listing listing, ListingStatus from, UUID actor) {
        if (from != listing.getStatus()) {
            history.save(ListingStatusChange.of(listing.getId(), from, listing.getStatus(), actor, Instant.now()));
        }
        listings.saveAndFlush(listing);
    }

    /** Annonce visible du public, à laquelle on peut adresser une demande d'achat ({@code 404} sinon). */
    @Transactional(readOnly = true)
    public RequestableListing requestable(UUID id) {
        Listing listing = listings.findById(id)
                .filter(found -> !found.isDeleted())
                .filter(this::publiclyVisible)
                .orElseThrow(ListingService::notFound);
        return new RequestableListing(listing.getId(), listing.getSellerId(), listing.getProductId());
    }

    public record RequestableListing(UUID id, UUID sellerId, UUID productId) {}

    @Transactional(readOnly = true)
    public PageResponse<ListingView> mine(UUID sellerId, ListingStatus status, PageQuery query) {
        var pageable = query.toPageable(MY_SORTS, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<Listing> page = status == null
                ? listings.findBySellerIdAndDeletedAtIsNull(sellerId, pageable)
                : listings.findBySellerIdAndStatusAndDeletedAtIsNull(sellerId, status, pageable);
        List<ListingView> views = toViews(page.getContent(), sellerId, Map.of());
        return PageResponse.of(views, query, page.getTotalElements());
    }

    /** Passe en {@code EXPIRED} les annonces dont la disponibilité est dépassée (par lots). */
    @Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT15M")
    @Transactional
    public int expireDueListings() {
        Instant now = Instant.now();
        List<Listing> due = listings.findTop200ByStatusInAndDeletedAtIsNullAndExpiresAtLessThanEqual(
                EnumSet.of(ListingStatus.PUBLISHED, ListingStatus.PAUSED), now);
        int expired = 0;
        for (Listing listing : due) {
            ListingStatus from = listing.getStatus();
            if (listing.expireIfDue(now)) {
                history.save(ListingStatusChange.of(listing.getId(), from, ListingStatus.EXPIRED, null, now));
                expired++;
            }
        }
        if (expired > 0) {
            log.info("Annonces expirées : {}", expired);
        }
        return expired;
    }

    /** Vues de plusieurs annonces (recherche) : une requête par source, pas de N+1. */
    @Transactional(readOnly = true)
    public List<ListingView> toViews(List<Listing> page, UUID viewer, Map<UUID, Integer> distancesKm) {
        if (page.isEmpty()) {
            return List.of();
        }
        Map<UUID, ProductRef> products =
                catalog.productsById(page.stream().map(Listing::getProductId).collect(Collectors.toSet()));
        Map<UUID, PublicProfile> sellers =
                profiles.of(page.stream().map(Listing::getSellerId).collect(Collectors.toSet()));
        Map<UUID, MediaUrls> photos = media.urlsById(
                page.stream().flatMap(l -> l.getPhotoIds().stream()).collect(Collectors.toSet()));
        return page.stream()
                .map(listing -> view(listing, viewer, products, sellers, photos, distancesKm.get(listing.getId())))
                .toList();
    }

    private ListingView toView(Listing listing, UUID viewer, Integer distanceKm) {
        return toViews(List.of(listing), viewer, distanceKm == null ? Map.of() : Map.of(listing.getId(), distanceKm))
                .getFirst();
    }

    private static ListingView view(
            Listing listing,
            UUID viewer,
            Map<UUID, ProductRef> products,
            Map<UUID, PublicProfile> sellers,
            Map<UUID, MediaUrls> photos,
            Integer distanceKm) {
        boolean mine = listing.getSellerId().equals(viewer);
        ProductRef product = products.get(listing.getProductId());
        PublicProfile seller = sellers.get(listing.getSellerId());
        Point point = listing.getLocation();
        return new ListingView(
                listing.getId(),
                new ListingView.Seller(
                        listing.getSellerId(),
                        seller != null ? seller.displayName() : null,
                        seller != null && seller.verified()),
                product != null ? product.code() : null,
                product != null ? product.categoryCode() : null,
                listing.getDescription(),
                listing.getQuantity(),
                listing.getUnitCode(),
                listing.getQuantityBase(),
                listing.getPriceXof(),
                listing.isNegotiable(),
                listing.getAvailableFrom(),
                listing.getAvailableUntil(),
                listing.getRegionCode(),
                listing.getLocality(),
                mine && point != null ? new GeoPoint(point.getY(), point.getX()) : null,
                distanceKm,
                listing.getPhotoIds().stream()
                        .map(photos::get)
                        .filter(Objects::nonNull)
                        .toList(),
                listing.getStatus(),
                listing.getPublishedAt(),
                listing.getExpiresAt(),
                listing.getUpdatedAt(),
                listing.getVersion(),
                mine,
                mine ? listing.getRemovalReason() : null);
    }

    private ListingView recordAndView(Listing listing, ListingStatus from, UUID actor) {
        history.save(ListingStatusChange.of(listing.getId(), from, listing.getStatus(), actor, Instant.now()));
        listings.saveAndFlush(listing);
        return toView(listing, actor, null);
    }

    /** Annonce du vendeur ; {@code 403} si elle est visible mais à un autre, {@code 404} sinon. */
    private Listing ownedForChange(UUID actor, UUID id) {
        Listing listing =
                listings.findById(id).filter(found -> !found.isDeleted()).orElseThrow(ListingService::notFound);
        if (listing.getSellerId().equals(actor)) {
            return listing;
        }
        if (publiclyVisible(listing)) {
            throw new BusinessException(MarketplaceErrorCode.LISTING_NOT_OWNED, "Annonce d'un autre vendeur");
        }
        throw notFound();
    }

    private boolean publiclyVisible(Listing listing) {
        if (!listing.isPublished()) {
            return false;
        }
        PublicProfile seller = profiles.of(Set.of(listing.getSellerId())).get(listing.getSellerId());
        return seller != null && seller.active();
    }

    private ListingTerms resolve(UUID sellerId, ListingDraft draft) {
        ProductRef product = catalog.activeProduct(draft.productCode())
                .orElseThrow(() ->
                        new BusinessException(MarketplaceErrorCode.LISTING_PRODUCT_INVALID, "Produit indisponible"));
        UnitRef unit = catalog.activeUnit(draft.unitCode())
                .orElseThrow(
                        () -> new BusinessException(MarketplaceErrorCode.LISTING_UNIT_INVALID, "Unité indisponible"));
        if (!catalog.regionExists(draft.regionCode())) {
            throw new BusinessException(MarketplaceErrorCode.LISTING_REGION_INVALID, "Région inconnue");
        }
        ListingTerms terms = new ListingTerms(
                product.id(),
                blankToNull(draft.description()),
                draft.quantity(),
                unit.code(),
                unit.kgFactor(),
                draft.priceXof(),
                draft.negotiable(),
                draft.availableFrom(),
                draft.availableUntil(),
                draft.regionCode(),
                blankToNull(draft.locality()),
                toPoint(draft.location()),
                draft.photoIds());
        media.requireReadyAndOwned(sellerId, terms.photoIds());
        return terms;
    }

    private void requirePhotosFree(Collection<UUID> photoIds, UUID listingId) {
        if (listings.anyPhotoUsedElsewhere(photoIds, listingId)) {
            throw new BusinessException(MarketplaceErrorCode.LISTING_PHOTO_IN_USE, "Photo déjà utilisée");
        }
    }

    private static Point toPoint(GeoPoint location) {
        return location == null ? null : WGS84.createPoint(new Coordinate(location.longitude(), location.latitude()));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static BusinessException notFound() {
        return new BusinessException(MarketplaceErrorCode.LISTING_NOT_FOUND, "Annonce introuvable");
    }
}
