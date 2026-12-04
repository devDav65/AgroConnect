package tg.agriconnect.trade.application;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tg.agriconnect.catalog.CatalogLookup;
import tg.agriconnect.catalog.CatalogLookup.ProductRef;
import tg.agriconnect.common.error.BusinessException;
import tg.agriconnect.common.error.CommonErrorCode;
import tg.agriconnect.common.pagination.PageQuery;
import tg.agriconnect.common.pagination.PageResponse;
import tg.agriconnect.identity.PublicProfiles;
import tg.agriconnect.identity.PublicProfiles.PublicProfile;
import tg.agriconnect.marketplace.TradeSupport;
import tg.agriconnect.notification.NotificationRequested;
import tg.agriconnect.notification.NotificationSubject;
import tg.agriconnect.notification.NotificationType;
import tg.agriconnect.trade.application.OrderView.Step;
import tg.agriconnect.trade.domain.Negotiation;
import tg.agriconnect.trade.domain.Offer;
import tg.agriconnect.trade.domain.Order;
import tg.agriconnect.trade.domain.OrderEvent;
import tg.agriconnect.trade.domain.OrderStatus;
import tg.agriconnect.trade.domain.OrderStatusChange;
import tg.agriconnect.trade.domain.TradeErrorCode;
import tg.agriconnect.trade.infrastructure.NegotiationRepository;
import tg.agriconnect.trade.infrastructure.OfferRepository;
import tg.agriconnect.trade.infrastructure.OrderRepository;
import tg.agriconnect.trade.infrastructure.OrderStatusChangeRepository;

/**
 * Commandes (ADR 0010) : création par l'acceptation d'une offre, avec réservation du stock dans la
 * même transaction ; livraison, réception, paiement déclaré puis confirmé, annulation qui rend le
 * stock. Visibles des deux parties seulement.
 */
@Service
public class OrderService {

    /** Côté du lecteur dans la liste de ses commandes. */
    public enum Side {
        BUYER,
        SELLER
    }

    private static final Map<String, String> SORTS = Map.of("createdAt", "createdAt", "updatedAt", "updatedAt");
    private static final Sort RECENT = Sort.by(Sort.Direction.DESC, "createdAt");

    private final OrderRepository orders;
    private final OrderStatusChangeRepository history;
    private final NegotiationRepository negotiations;
    private final OfferRepository offers;
    private final NegotiationService negotiationService;
    private final TradeSupport marketplace;
    private final CatalogLookup catalog;
    private final PublicProfiles profiles;
    private final ApplicationEventPublisher events;

    OrderService(
            OrderRepository orders,
            OrderStatusChangeRepository history,
            NegotiationRepository negotiations,
            OfferRepository offers,
            NegotiationService negotiationService,
            TradeSupport marketplace,
            CatalogLookup catalog,
            PublicProfiles profiles,
            ApplicationEventPublisher events) {
        this.orders = orders;
        this.history = history;
        this.negotiations = negotiations;
        this.offers = offers;
        this.negotiationService = negotiationService;
        this.marketplace = marketplace;
        this.catalog = catalog;
        this.profiles = profiles;
        this.events = events;
    }

    /**
     * Accepte la dernière offre de l'autre partie : négociation conclue, stock réservé (annonce
     * verrouillée) et commande {@code CONFIRMED}, dans une seule transaction.
     */
    @Transactional
    public OrderView accept(UUID actor, UUID negotiationId, long expectedVersion, UUID offerId) {
        Negotiation negotiation = negotiationService.forParty(actor, negotiationId);
        NegotiationService.requireVersion(negotiation, expectedVersion);
        Instant now = Instant.now();
        negotiation.accept(actor, offerId, now);
        Offer offer = offers.findById(offerId).orElseThrow();
        marketplace.reserve(negotiation.getListingId(), offer.getQuantity(), actor);
        negotiations.saveAndFlush(negotiation);
        Order order = new Order(negotiation, offer);
        orders.saveAndFlush(order);
        history.save(new OrderStatusChange(order, OrderEvent.CONFIRMED, actor, now));
        return notifyOther(toView(order, actor, true), NotificationType.NEGOTIATION_AGREED);
    }

    @Transactional
    public OrderView deliver(UUID actor, UUID id, long version) {
        Order order = forParty(actor, id, version);
        return record(order, order.deliver(actor), actor);
    }

    @Transactional
    public OrderView receive(UUID actor, UUID id, long version) {
        Order order = forParty(actor, id, version);
        return record(order, order.receive(actor), actor);
    }

    @Transactional
    public OrderView declarePayment(UUID actor, UUID id, long version) {
        Order order = forParty(actor, id, version);
        return record(order, order.declarePayment(actor), actor);
    }

    @Transactional
    public OrderView confirmPayment(UUID actor, UUID id, long version) {
        Order order = forParty(actor, id, version);
        return record(order, order.confirmPayment(actor), actor);
    }

    /** Annulation : la quantité revient sur l'annonce (republiée si la commande l'avait épuisée). */
    @Transactional
    public OrderView cancel(UUID actor, UUID id, long version, String reason) {
        Order order = forParty(actor, id, version);
        OrderEvent event = order.cancel(actor, reason);
        marketplace.release(order.getListingId(), order.getQuantity(), actor);
        return record(order, event, actor);
    }

    @Transactional(readOnly = true)
    public OrderView view(UUID actor, UUID id) {
        return toView(visible(actor, id), actor, true);
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderView> mine(UUID actor, Side side, OrderStatus status, PageQuery query) {
        var pageable = query.toPageable(SORTS, RECENT);
        Page<Order> page = side == Side.SELLER
                ? (status == null
                        ? orders.findBySellerId(actor, pageable)
                        : orders.findBySellerIdAndStatus(actor, status, pageable))
                : (status == null
                        ? orders.findByBuyerId(actor, pageable)
                        : orders.findByBuyerIdAndStatus(actor, status, pageable));
        return PageResponse.of(toViews(page.getContent(), actor, false), query, page.getTotalElements());
    }

    private Order visible(UUID actor, UUID id) {
        return orders.findById(id)
                .filter(found -> found.isParty(actor))
                .orElseThrow(() -> new BusinessException(TradeErrorCode.ORDER_NOT_FOUND, "Commande introuvable"));
    }

    private Order forParty(UUID actor, UUID id, long expectedVersion) {
        Order order = visible(actor, id);
        if (!Objects.equals(order.getVersion(), expectedVersion)) {
            throw new BusinessException(CommonErrorCode.CONFLICT, "Commande modifiée entre-temps");
        }
        return order;
    }

    private OrderView record(Order order, OrderEvent event, UUID actor) {
        orders.saveAndFlush(order);
        history.save(new OrderStatusChange(order, event, actor, Instant.now()));
        return notifyOther(toView(order, actor, true), notificationOf(event));
    }

    private static NotificationType notificationOf(OrderEvent event) {
        return switch (event) {
            case CONFIRMED -> NotificationType.NEGOTIATION_AGREED;
            case DELIVERED -> NotificationType.ORDER_DELIVERED;
            case RECEIVED -> NotificationType.ORDER_RECEIVED;
            case PAYMENT_DECLARED -> NotificationType.PAYMENT_DECLARED;
            case PAYMENT_CONFIRMED -> NotificationType.PAYMENT_CONFIRMED;
            case CANCELLED -> NotificationType.ORDER_CANCELLED;
        };
    }

    /** Notifie l'autre partie que l'auteur de l'action (ADR 0011). */
    private OrderView notifyOther(OrderView view, NotificationType type) {
        boolean buyerActs = view.viewerRole() == ViewerRole.BUYER;
        Party recipient = buyerActs ? view.seller() : view.buyer();
        Party actor = buyerActs ? view.buyer() : view.seller();
        events.publishEvent(new NotificationRequested(
                recipient.id(), type, NotificationSubject.ORDER, view.id(), view.productCode(), actor.displayName()));
        return view;
    }

    private OrderView toView(Order order, UUID viewer, boolean withHistory) {
        return toViews(List.of(order), viewer, withHistory).getFirst();
    }

    private List<OrderView> toViews(List<Order> page, UUID viewer, boolean withHistory) {
        if (page.isEmpty()) {
            return List.of();
        }
        Map<UUID, ProductRef> products =
                catalog.productsById(page.stream().map(Order::getProductId).collect(Collectors.toSet()));
        Set<UUID> people = new HashSet<>();
        page.forEach(order -> {
            people.add(order.getBuyerId());
            people.add(order.getSellerId());
        });
        Map<UUID, PublicProfile> parties = profiles.of(people);
        return page.stream()
                .map(order -> {
                    ProductRef product = products.get(order.getProductId());
                    List<Step> steps = withHistory
                            ? history.findByOrderIdOrderByChangedAt(order.getId()).stream()
                                    .map(change -> new Step(
                                            change.getEvent(),
                                            role(order, change.getChangedBy()),
                                            change.getChangedAt()))
                                    .toList()
                            : List.of();
                    return new OrderView(
                            order.getId(),
                            order.getNegotiationId(),
                            order.getListingId(),
                            NegotiationService.party(order.getBuyerId(), parties),
                            NegotiationService.party(order.getSellerId(), parties),
                            product != null ? product.code() : null,
                            product != null ? product.categoryCode() : null,
                            order.getQuantity(),
                            order.getUnitCode(),
                            order.getQuantityBase(),
                            order.getUnitPriceXof(),
                            order.getTotalXof(),
                            order.getDeliveryDate(),
                            order.getStatus(),
                            order.getPaymentStatus(),
                            order.getCancelReason(),
                            role(order, order.getCancelledBy()),
                            steps,
                            order.getCreatedAt(),
                            order.getUpdatedAt(),
                            order.getVersion(),
                            role(order, viewer));
                })
                .toList();
    }

    private static ViewerRole role(Order order, UUID userId) {
        if (userId == null) {
            return null;
        }
        return order.getBuyerId().equals(userId) ? ViewerRole.BUYER : ViewerRole.SELLER;
    }
}
