package tg.agriconnect.trade.application;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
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
import tg.agriconnect.common.error.BusinessException;
import tg.agriconnect.common.error.CommonErrorCode;
import tg.agriconnect.common.pagination.PageQuery;
import tg.agriconnect.common.pagination.PageResponse;
import tg.agriconnect.common.ratelimit.RateLimitPolicy;
import tg.agriconnect.common.ratelimit.RateLimiter;
import tg.agriconnect.identity.PublicProfiles;
import tg.agriconnect.identity.PublicProfiles.PublicProfile;
import tg.agriconnect.marketplace.TradeSupport;
import tg.agriconnect.marketplace.TradeSupport.ListingFacts;
import tg.agriconnect.marketplace.TradeSupport.RequestFacts;
import tg.agriconnect.notification.NotificationRequested;
import tg.agriconnect.notification.NotificationSubject;
import tg.agriconnect.notification.NotificationType;
import tg.agriconnect.trade.application.NegotiationView.OfferView;
import tg.agriconnect.trade.domain.Negotiation;
import tg.agriconnect.trade.domain.NegotiationStatus;
import tg.agriconnect.trade.domain.Offer;
import tg.agriconnect.trade.domain.OfferTerms;
import tg.agriconnect.trade.domain.Order;
import tg.agriconnect.trade.domain.TradeErrorCode;
import tg.agriconnect.trade.infrastructure.NegotiationRepository;
import tg.agriconnect.trade.infrastructure.OfferRepository;
import tg.agriconnect.trade.infrastructure.OrderRepository;

/**
 * Négociations (ADR 0010) : ouverture avec une première offre, contre-offres alternées, rupture,
 * expiration. Visibles des deux parties seulement : tout autre lecteur reçoit {@code 404}.
 */
@Service
public class NegotiationService {

    static final RateLimitPolicy OFFERS_PER_USER = new RateLimitPolicy("trade-offer-user", 60, Duration.ofHours(1));
    /** Date de livraison : au plus un an après aujourd'hui. */
    static final int MAX_DELIVERY_HORIZON_DAYS = 366;

    private static final Logger log = LoggerFactory.getLogger(NegotiationService.class);
    private static final Map<String, String> SORTS = Map.of("updatedAt", "updatedAt", "createdAt", "createdAt");
    private static final Sort RECENT = Sort.by(Sort.Direction.DESC, "updatedAt");

    private final NegotiationRepository negotiations;
    private final OfferRepository offers;
    private final TradeSupport marketplace;
    private final CatalogLookup catalog;
    private final PublicProfiles profiles;
    private final RateLimiter rateLimiter;
    private final OrderRepository orders;
    private final ApplicationEventPublisher events;

    NegotiationService(
            NegotiationRepository negotiations,
            OfferRepository offers,
            TradeSupport marketplace,
            CatalogLookup catalog,
            PublicProfiles profiles,
            RateLimiter rateLimiter,
            OrderRepository orders,
            ApplicationEventPublisher events) {
        this.negotiations = negotiations;
        this.offers = offers;
        this.marketplace = marketplace;
        this.catalog = catalog;
        this.profiles = profiles;
        this.rateLimiter = rateLimiter;
        this.orders = orders;
        this.events = events;
    }

    /**
     * Ouvre une négociation avec une première offre : sur une demande ciblée acceptée (acheteur ou
     * vendeur), ou sur un besoin ouvert (producteur qui cite son annonce du même produit).
     */
    @Transactional
    public NegotiationView open(UUID actor, UUID clientId, UUID purchaseRequestId, UUID listingId, OfferTerms terms) {
        rateLimiter.consume(OFFERS_PER_USER, actor.toString());
        if (clientId != null && negotiations.existsById(clientId)) {
            throw new BusinessException(TradeErrorCode.NEGOTIATION_ALREADY_EXISTS, "Identifiant déjà utilisé");
        }
        Instant now = Instant.now();
        requireDeliveryDate(terms.deliveryDate(), now);
        RequestFacts request = marketplace.purchaseRequest(actor, purchaseRequestId);
        Negotiation.Parties parties =
                request.targeted() ? targetedParties(request, listingId) : openNeedParties(actor, request, listingId);
        if (!request.openForOffers()) {
            throw sourceInvalid("Demande non acceptée, ou besoin fermé ou échu");
        }
        if (negotiations.existsByPurchaseRequestIdAndListingId(parties.purchaseRequestId(), parties.listingId())) {
            throw alreadyExists();
        }
        Negotiation negotiation = new Negotiation(clientId, parties, now);
        Offer offer = negotiation.offer(actor, terms, kgFactor(parties.unitCode()), now);
        try {
            negotiations.saveAndFlush(negotiation);
            offers.saveAndFlush(offer);
        } catch (DataIntegrityViolationException e) {
            // Deux ouvertures simultanées : la contrainte d'unicité (demande, annonce) a tranché.
            throw alreadyExists();
        }
        return notifyOther(toView(negotiation, actor, true), NotificationType.OFFER_RECEIVED);
    }

    @Transactional
    public NegotiationView counter(UUID actor, UUID id, long expectedVersion, OfferTerms terms) {
        rateLimiter.consume(OFFERS_PER_USER, actor.toString());
        Negotiation negotiation = forParty(actor, id);
        requireVersion(negotiation, expectedVersion);
        Instant now = Instant.now();
        requireDeliveryDate(terms.deliveryDate(), now);
        Offer offer = negotiation.offer(actor, terms, kgFactor(negotiation.getUnitCode()), now);
        negotiations.saveAndFlush(negotiation);
        offers.saveAndFlush(offer);
        return notifyOther(toView(negotiation, actor, true), NotificationType.OFFER_RECEIVED);
    }

    @Transactional
    public NegotiationView breakOff(UUID actor, UUID id, long expectedVersion) {
        Negotiation negotiation = forParty(actor, id);
        requireVersion(negotiation, expectedVersion);
        negotiation.breakOff(actor, Instant.now());
        negotiations.saveAndFlush(negotiation);
        return notifyOther(toView(negotiation, actor, true), NotificationType.NEGOTIATION_BROKEN);
    }

    @Transactional(readOnly = true)
    public NegotiationView view(UUID actor, UUID id) {
        return toView(forParty(actor, id), actor, true);
    }

    /** Mes négociations (acheteur ou vendeur), les plus récemment actives d'abord. */
    @Transactional(readOnly = true)
    public PageResponse<NegotiationView> mine(
            UUID actor, NegotiationStatus status, UUID purchaseRequestId, PageQuery query) {
        Page<Negotiation> page =
                negotiations.findForParty(actor, status, purchaseRequestId, query.toPageable(SORTS, RECENT));
        return PageResponse.of(toViews(page.getContent(), actor, false), query, page.getTotalElements());
    }

    /** Passe en {@code EXPIRED} les négociations sans offre depuis 14 jours (par lots). */
    @Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT15M")
    @Transactional
    public int expireDueNegotiations() {
        Instant now = Instant.now();
        int expired = 0;
        for (Negotiation negotiation :
                negotiations.findTop200ByStatusAndExpiresAtLessThanEqual(NegotiationStatus.OPEN, now)) {
            if (negotiation.expireIfDue(now)) {
                expired++;
            }
        }
        if (expired > 0) {
            log.info("Négociations expirées : {}", expired);
        }
        return expired;
    }

    /** Négociation dont {@code actor} est partie ; {@code 404} sinon. */
    Negotiation forParty(UUID actor, UUID id) {
        return negotiations
                .findById(id)
                .filter(found -> found.isParty(actor))
                .orElseThrow(
                        () -> new BusinessException(TradeErrorCode.NEGOTIATION_NOT_FOUND, "Négociation introuvable"));
    }

    static void requireVersion(Negotiation negotiation, long expectedVersion) {
        if (!Objects.equals(negotiation.getVersion(), expectedVersion)) {
            throw new BusinessException(CommonErrorCode.CONFLICT, "Négociation modifiée entre-temps");
        }
    }

    private Negotiation.Parties targetedParties(RequestFacts request, UUID listingId) {
        if (listingId != null && !listingId.equals(request.listingId())) {
            throw sourceInvalid("Annonce différente de celle de la demande");
        }
        ListingFacts listing = marketplace.availableListing(request.listingId());
        return new Negotiation.Parties(
                request.id(),
                listing.id(),
                request.buyerId(),
                listing.sellerId(),
                listing.productId(),
                listing.unitCode());
    }

    private Negotiation.Parties openNeedParties(UUID actor, RequestFacts request, UUID listingId) {
        if (listingId == null) {
            throw sourceInvalid("Annonce obligatoire pour répondre à un besoin");
        }
        if (request.buyerId().equals(actor)) {
            throw sourceInvalid("Besoin de l'appelant");
        }
        ListingFacts listing = marketplace.availableListing(listingId);
        if (!listing.sellerId().equals(actor) || !listing.productId().equals(request.productId())) {
            throw sourceInvalid("Annonce d'un autre vendeur ou d'un autre produit");
        }
        return new Negotiation.Parties(
                request.id(), listing.id(), request.buyerId(), actor, listing.productId(), listing.unitCode());
    }

    BigDecimal kgFactor(String unitCode) {
        return catalog.activeUnit(unitCode).map(CatalogLookup.UnitRef::kgFactor).orElse(null);
    }

    /** Notifie l'autre partie que le lecteur de {@code view} (ADR 0011). */
    private NegotiationView notifyOther(NegotiationView view, NotificationType type) {
        boolean buyerActs = view.viewerRole() == ViewerRole.BUYER;
        Party recipient = buyerActs ? view.seller() : view.buyer();
        Party actor = buyerActs ? view.buyer() : view.seller();
        events.publishEvent(new NotificationRequested(
                recipient.id(),
                type,
                NotificationSubject.NEGOTIATION,
                view.id(),
                view.productCode(),
                actor.displayName()));
        return view;
    }

    private static void requireDeliveryDate(LocalDate date, Instant now) {
        if (date == null) {
            return;
        }
        LocalDate today = LocalDate.ofInstant(now, ZoneOffset.UTC);
        if (date.isBefore(today) || date.isAfter(today.plusDays(MAX_DELIVERY_HORIZON_DAYS))) {
            throw new BusinessException(TradeErrorCode.OFFER_INVALID, "Date de livraison hors limites");
        }
    }

    NegotiationView toView(Negotiation negotiation, UUID viewer, boolean withOffers) {
        return toViews(List.of(negotiation), viewer, withOffers).getFirst();
    }

    /** Vues de plusieurs négociations : une requête par source, pas de N+1. */
    private List<NegotiationView> toViews(List<Negotiation> page, UUID viewer, boolean withOffers) {
        if (page.isEmpty()) {
            return List.of();
        }
        Map<UUID, ProductRef> products = catalog.productsById(
                page.stream().map(Negotiation::getProductId).collect(Collectors.toSet()));
        Set<UUID> people = new HashSet<>();
        page.forEach(n -> {
            people.add(n.getBuyerId());
            people.add(n.getSellerId());
        });
        Map<UUID, PublicProfile> parties = profiles.of(people);
        Map<UUID, Offer> lastOffers = offers
                .findByIdIn(page.stream()
                        .map(Negotiation::getLastOfferId)
                        .filter(Objects::nonNull)
                        .collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(Offer::getId, Function.identity()));
        Map<UUID, UUID> orderIds = orders
                .findByNegotiationIdIn(page.stream()
                        .filter(n -> n.getStatus() == NegotiationStatus.AGREED)
                        .map(Negotiation::getId)
                        .collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(Order::getNegotiationId, Order::getId));
        Instant now = Instant.now();
        return page.stream()
                .map(n -> {
                    List<OfferView> all = withOffers
                            ? offers.findByNegotiationIdOrderBySequence(n.getId()).stream()
                                    .map(offer -> offerView(n, offer))
                                    .toList()
                            : List.of();
                    Offer last = lastOffers.get(n.getLastOfferId());
                    ProductRef product = products.get(n.getProductId());
                    return new NegotiationView(
                            n.getId(),
                            n.isActive(now) || n.getStatus() != NegotiationStatus.OPEN
                                    ? n.getStatus()
                                    : NegotiationStatus.EXPIRED,
                            n.getPurchaseRequestId(),
                            n.getListingId(),
                            party(n.getBuyerId(), parties),
                            party(n.getSellerId(), parties),
                            product != null ? product.code() : null,
                            product != null ? product.categoryCode() : null,
                            n.getUnitCode(),
                            all,
                            last == null ? null : offerView(n, last),
                            n.isActive(now) && !viewer.equals(n.getLastOfferBy()),
                            orderIds.get(n.getId()),
                            n.getCreatedAt(),
                            n.getExpiresAt(),
                            n.getEndedAt(),
                            n.getUpdatedAt(),
                            n.getVersion(),
                            role(n, viewer));
                })
                .toList();
    }

    private static OfferView offerView(Negotiation negotiation, Offer offer) {
        return new OfferView(
                offer.getId(),
                offer.getSequence(),
                role(negotiation, offer.getAuthorId()),
                offer.getQuantity(),
                offer.getQuantityBase(),
                offer.getUnitPriceXof(),
                offer.totalXof(),
                offer.getDeliveryDate(),
                offer.getNote(),
                offer.getCreatedAt());
    }

    private static ViewerRole role(Negotiation negotiation, UUID userId) {
        return negotiation.getBuyerId().equals(userId) ? ViewerRole.BUYER : ViewerRole.SELLER;
    }

    static Party party(UUID id, Map<UUID, PublicProfile> parties) {
        PublicProfile profile = parties.get(id);
        return new Party(id, profile != null ? profile.displayName() : null, profile != null && profile.verified());
    }

    private static BusinessException sourceInvalid(String message) {
        return new BusinessException(TradeErrorCode.NEGOTIATION_SOURCE_INVALID, message);
    }

    private static BusinessException alreadyExists() {
        return new BusinessException(
                TradeErrorCode.NEGOTIATION_ALREADY_EXISTS,
                "Négociation déjà ouverte pour cette demande et cette annonce");
    }
}
