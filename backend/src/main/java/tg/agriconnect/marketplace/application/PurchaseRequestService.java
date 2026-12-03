package tg.agriconnect.marketplace.application;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tg.agriconnect.catalog.CatalogLookup;
import tg.agriconnect.catalog.CatalogLookup.ProductRef;
import tg.agriconnect.catalog.CatalogLookup.UnitRef;
import tg.agriconnect.common.error.BusinessException;
import tg.agriconnect.common.pagination.PageQuery;
import tg.agriconnect.common.pagination.PageResponse;
import tg.agriconnect.common.ratelimit.RateLimitPolicy;
import tg.agriconnect.common.ratelimit.RateLimiter;
import tg.agriconnect.identity.PublicProfiles;
import tg.agriconnect.identity.PublicProfiles.PublicProfile;
import tg.agriconnect.marketplace.application.ListingService.RequestableListing;
import tg.agriconnect.marketplace.application.PurchaseRequestView.Party;
import tg.agriconnect.marketplace.application.PurchaseRequestView.Role;
import tg.agriconnect.marketplace.domain.MarketplaceErrorCode;
import tg.agriconnect.marketplace.domain.PurchaseRequest;
import tg.agriconnect.marketplace.domain.PurchaseRequestKind;
import tg.agriconnect.marketplace.domain.PurchaseRequestStatus;
import tg.agriconnect.marketplace.domain.PurchaseRequestStatusChange;
import tg.agriconnect.marketplace.infrastructure.OpenNeedsQuery;
import tg.agriconnect.marketplace.infrastructure.PurchaseRequestRepository;
import tg.agriconnect.marketplace.infrastructure.PurchaseRequestStatusChangeRepository;
import tg.agriconnect.notification.NotificationRequested;
import tg.agriconnect.notification.NotificationSubject;
import tg.agriconnect.notification.NotificationType;

/**
 * Demandes d'achat (ADR 0009) : création par l'acheteur, réponse du vendeur, besoins ouverts
 * consultés par les producteurs.
 *
 * <p>Visibilité : l'acheteur voit ses demandes ; le vendeur ciblé voit celles qui le concernent ;
 * un producteur voit les besoins ouverts actifs d'acheteurs actifs. Toute autre demande n'existe
 * pas pour le lecteur ({@code 404}). Visible mais réservée à l'autre partie : {@code 403}.
 */
@Service
public class PurchaseRequestService {

    static final RateLimitPolicy CREATIONS_PER_USER =
            new RateLimitPolicy("purchase-request-create-user", 30, Duration.ofHours(1));

    private static final Logger log = LoggerFactory.getLogger(PurchaseRequestService.class);
    private static final Map<String, String> SORTS = Map.of("createdAt", "createdAt", "updatedAt", "updatedAt");
    private static final Sort NEWEST = Sort.by(Sort.Direction.DESC, "createdAt");

    private final PurchaseRequestRepository requests;
    private final PurchaseRequestStatusChangeRepository history;
    private final OpenNeedsQuery openNeeds;
    private final ListingService listings;
    private final CatalogLookup catalog;
    private final PublicProfiles profiles;
    private final RateLimiter rateLimiter;
    private final ApplicationEventPublisher events;

    PurchaseRequestService(
            PurchaseRequestRepository requests,
            PurchaseRequestStatusChangeRepository history,
            OpenNeedsQuery openNeeds,
            ListingService listings,
            CatalogLookup catalog,
            PublicProfiles profiles,
            RateLimiter rateLimiter,
            ApplicationEventPublisher events) {
        this.requests = requests;
        this.history = history;
        this.openNeeds = openNeeds;
        this.listings = listings;
        this.catalog = catalog;
        this.profiles = profiles;
        this.rateLimiter = rateLimiter;
        this.events = events;
    }

    @Transactional
    public PurchaseRequestView create(UUID buyerId, UUID clientId, PurchaseRequestDraft draft) {
        rateLimiter.consume(CREATIONS_PER_USER, buyerId.toString());
        if (clientId != null && requests.existsById(clientId)) {
            throw new BusinessException(
                    MarketplaceErrorCode.PURCHASE_REQUEST_ALREADY_EXISTS, "Identifiant déjà utilisé");
        }
        Instant now = Instant.now();
        requireNeededBy(draft.neededBy(), now);
        UnitRef unit = catalog.activeUnit(draft.unitCode()).orElseThrow(() -> invalid("Unité indisponible"));
        String region = draft.regionCode();
        if (region != null && !catalog.regionExists(region)) {
            throw invalid("Région inconnue");
        }
        PurchaseRequest request;
        if (draft.listingId() != null) {
            RequestableListing listing = listings.requestable(draft.listingId());
            if (listing.sellerId().equals(buyerId)) {
                throw new BusinessException(MarketplaceErrorCode.PURCHASE_REQUEST_OWN_LISTING, "Votre propre annonce");
            }
            if (requests.existsByBuyerIdAndListingIdAndStatus(buyerId, listing.id(), PurchaseRequestStatus.PENDING)) {
                throw new BusinessException(
                        MarketplaceErrorCode.PURCHASE_REQUEST_ALREADY_PENDING, "Demande déjà en attente");
            }
            request = PurchaseRequest.targeted(
                    clientId, buyerId, listing.id(), listing.sellerId(), terms(listing.productId(), unit, draft), now);
        } else {
            if (region == null) {
                throw invalid("Région obligatoire pour un besoin ouvert");
            }
            ProductRef product =
                    catalog.activeProduct(draft.productCode()).orElseThrow(() -> invalid("Produit indisponible"));
            request = PurchaseRequest.open(clientId, buyerId, terms(product.id(), unit, draft), now);
        }
        try {
            requests.saveAndFlush(request);
        } catch (DataIntegrityViolationException e) {
            // Deux envois simultanés : l'index unique des demandes en attente a tranché.
            throw new BusinessException(
                    MarketplaceErrorCode.PURCHASE_REQUEST_ALREADY_PENDING, "Demande déjà en attente");
        }
        history.save(new PurchaseRequestStatusChange(request.getId(), null, request.getStatus(), buyerId, now));
        PurchaseRequestView view = toView(request, buyerId);
        if (view.seller() != null) {
            notify(view.seller().id(), NotificationType.PURCHASE_REQUEST_RECEIVED, view, view.buyer());
        }
        return view;
    }

    @Transactional(readOnly = true)
    public PurchaseRequestView view(UUID viewer, boolean canRespond, UUID id) {
        return toView(visible(viewer, canRespond, id), viewer);
    }

    @Transactional
    public PurchaseRequestView accept(UUID actor, boolean canRespond, UUID id) {
        PurchaseRequest request = asSeller(actor, canRespond, id);
        PurchaseRequestView view = record(request, request.accept(), actor);
        notify(view.buyer().id(), NotificationType.PURCHASE_REQUEST_ACCEPTED, view, view.seller());
        return view;
    }

    @Transactional
    public PurchaseRequestView decline(UUID actor, boolean canRespond, UUID id) {
        PurchaseRequest request = asSeller(actor, canRespond, id);
        PurchaseRequestView view = record(request, request.decline(), actor);
        notify(view.buyer().id(), NotificationType.PURCHASE_REQUEST_DECLINED, view, view.seller());
        return view;
    }

    @Transactional
    public PurchaseRequestView cancel(UUID actor, boolean canRespond, UUID id) {
        PurchaseRequest request = visible(actor, canRespond, id);
        if (!request.getBuyerId().equals(actor)) {
            throw notAllowed();
        }
        return record(request, request.cancel(), actor);
    }

    /** Demandes envoyées par l'acheteur. */
    @Transactional(readOnly = true)
    public PageResponse<PurchaseRequestView> sent(UUID buyerId, PurchaseRequestStatus status, PageQuery query) {
        var pageable = query.toPageable(SORTS, NEWEST);
        Page<PurchaseRequest> page = status == null
                ? requests.findByBuyerId(buyerId, pageable)
                : requests.findByBuyerIdAndStatus(buyerId, status, pageable);
        return PageResponse.of(toViews(page.getContent(), buyerId), query, page.getTotalElements());
    }

    /** Demandes ciblées reçues par le vendeur. */
    @Transactional(readOnly = true)
    public PageResponse<PurchaseRequestView> received(UUID sellerId, PurchaseRequestStatus status, PageQuery query) {
        var pageable = query.toPageable(SORTS, NEWEST);
        Page<PurchaseRequest> page = status == null
                ? requests.findBySellerIdAndKind(sellerId, PurchaseRequestKind.TARGETED, pageable)
                : requests.findBySellerIdAndKindAndStatus(sellerId, PurchaseRequestKind.TARGETED, status, pageable);
        return PageResponse.of(toViews(page.getContent(), sellerId), query, page.getTotalElements());
    }

    /** Besoins ouverts actifs, les plus récents d'abord. */
    @Transactional(readOnly = true)
    public PageResponse<PurchaseRequestView> openNeeds(UUID viewer, OpenNeedsQuery.Filters filters, PageQuery query) {
        OpenNeedsQuery.Result result = openNeeds.find(filters, Instant.now(), query.size(), query.offset());
        Map<UUID, PurchaseRequest> byId = requests.findAllById(result.ids()).stream()
                .collect(Collectors.toMap(PurchaseRequest::getId, Function.identity()));
        List<PurchaseRequest> ordered =
                result.ids().stream().map(byId::get).filter(Objects::nonNull).toList();
        return PageResponse.of(toViews(ordered, viewer), query, result.total());
    }

    /** Passe en {@code EXPIRED} les demandes actives dont l'échéance est dépassée (par lots). */
    @Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT15M")
    @Transactional
    public int expireDueRequests() {
        Instant now = Instant.now();
        int expired = 0;
        for (PurchaseRequest request : requests.findTop200ByStatusInAndExpiresAtLessThanEqual(
                EnumSet.of(PurchaseRequestStatus.PENDING, PurchaseRequestStatus.OPEN), now)) {
            PurchaseRequestStatus from = request.getStatus();
            if (request.expireIfDue(now)) {
                history.save(new PurchaseRequestStatusChange(
                        request.getId(), from, PurchaseRequestStatus.EXPIRED, null, now));
                expired++;
            }
        }
        if (expired > 0) {
            log.info("Demandes d'achat expirées : {}", expired);
        }
        return expired;
    }

    /**
     * Demande vue par un acteur qui veut négocier ({@code 404} si elle ne lui est pas visible). Le
     * module trade décide ensuite si elle permet d'ouvrir une négociation.
     */
    @Transactional(readOnly = true)
    public PurchaseRequest forNegotiation(UUID viewer, UUID id) {
        return visible(viewer, true, id);
    }

    private PurchaseRequest visible(UUID viewer, boolean canRespond, UUID id) {
        PurchaseRequest request = requests.findById(id).orElseThrow(PurchaseRequestService::notFound);
        if (request.getBuyerId().equals(viewer) || viewer.equals(request.getSellerId())) {
            return request;
        }
        boolean openNeed = request.getKind() == PurchaseRequestKind.OPEN
                && request.getStatus() == PurchaseRequestStatus.OPEN
                && request.getExpiresAt().isAfter(Instant.now());
        if (openNeed && canRespond && buyerActive(request)) {
            return request;
        }
        throw notFound();
    }

    private PurchaseRequest asSeller(UUID actor, boolean canRespond, UUID id) {
        PurchaseRequest request = visible(actor, canRespond, id);
        if (!actor.equals(request.getSellerId())) {
            throw notAllowed();
        }
        return request;
    }

    private boolean buyerActive(PurchaseRequest request) {
        PublicProfile buyer = profiles.of(Set.of(request.getBuyerId())).get(request.getBuyerId());
        return buyer != null && buyer.active();
    }

    private PurchaseRequestView record(PurchaseRequest request, PurchaseRequestStatus from, UUID actor) {
        requests.saveAndFlush(request);
        history.save(new PurchaseRequestStatusChange(request.getId(), from, request.getStatus(), actor, Instant.now()));
        return toView(request, actor);
    }

    /** Notification in-app (ADR 0011), créée par le module notification après le commit. */
    private void notify(UUID recipient, NotificationType type, PurchaseRequestView view, Party actor) {
        events.publishEvent(new NotificationRequested(
                recipient,
                type,
                NotificationSubject.PURCHASE_REQUEST,
                view.id(),
                view.productCode(),
                actor != null ? actor.displayName() : null));
    }

    private static PurchaseRequest.Terms terms(UUID productId, UnitRef unit, PurchaseRequestDraft draft) {
        return new PurchaseRequest.Terms(
                productId,
                draft.quantity(),
                unit.code(),
                unit.kgFactor(),
                draft.proposedPriceXof(),
                draft.neededBy(),
                draft.regionCode(),
                blankToNull(draft.message()));
    }

    private static void requireNeededBy(LocalDate neededBy, Instant now) {
        if (neededBy == null) {
            return;
        }
        LocalDate today = LocalDate.ofInstant(now, ZoneOffset.UTC);
        if (neededBy.isBefore(today) || neededBy.isAfter(today.plusDays(PurchaseRequest.MAX_HORIZON_DAYS))) {
            throw invalid("Date souhaitée hors limites");
        }
    }

    private PurchaseRequestView toView(PurchaseRequest request, UUID viewer) {
        return toViews(List.of(request), viewer).getFirst();
    }

    /** Vues de plusieurs demandes : une requête par source, pas de N+1. */
    private List<PurchaseRequestView> toViews(List<PurchaseRequest> page, UUID viewer) {
        if (page.isEmpty()) {
            return List.of();
        }
        Map<UUID, ProductRef> products = catalog.productsById(
                page.stream().map(PurchaseRequest::getProductId).collect(Collectors.toSet()));
        Set<UUID> people = new HashSet<>();
        page.forEach(request -> {
            people.add(request.getBuyerId());
            if (request.getSellerId() != null) {
                people.add(request.getSellerId());
            }
        });
        Map<UUID, PublicProfile> parties = profiles.of(people);
        return page.stream()
                .map(request -> view(request, viewer, products.get(request.getProductId()), parties))
                .toList();
    }

    private static PurchaseRequestView view(
            PurchaseRequest request, UUID viewer, ProductRef product, Map<UUID, PublicProfile> parties) {
        Role role = request.getBuyerId().equals(viewer)
                ? Role.BUYER
                : viewer.equals(request.getSellerId()) ? Role.SELLER : Role.PRODUCER;
        return new PurchaseRequestView(
                request.getId(),
                request.getKind(),
                request.getStatus(),
                party(request.getBuyerId(), parties),
                request.getListingId(),
                request.getSellerId() == null ? null : party(request.getSellerId(), parties),
                product != null ? product.code() : null,
                product != null ? product.categoryCode() : null,
                request.getQuantity(),
                request.getUnitCode(),
                request.getQuantityBase(),
                request.getProposedPriceXof(),
                request.getNeededBy(),
                request.getRegionCode(),
                request.getMessage(),
                request.getCreatedAt(),
                request.getExpiresAt(),
                request.getUpdatedAt(),
                request.getVersion(),
                role);
    }

    private static Party party(UUID id, Map<UUID, PublicProfile> parties) {
        PublicProfile profile = parties.get(id);
        return new Party(id, profile != null ? profile.displayName() : null, profile != null && profile.verified());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(MarketplaceErrorCode.PURCHASE_REQUEST_INVALID, message);
    }

    private static BusinessException notAllowed() {
        return new BusinessException(
                MarketplaceErrorCode.PURCHASE_REQUEST_NOT_ALLOWED, "Action réservée à l'autre partie");
    }

    private static BusinessException notFound() {
        return new BusinessException(MarketplaceErrorCode.PURCHASE_REQUEST_NOT_FOUND, "Demande introuvable");
    }
}
