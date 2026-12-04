package tg.agriconnect.trade;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tg.agriconnect.common.error.BusinessException;
import tg.agriconnect.trade.domain.Order;
import tg.agriconnect.trade.domain.OrderStatus;
import tg.agriconnect.trade.domain.TradeErrorCode;
import tg.agriconnect.trade.infrastructure.NegotiationRepository;
import tg.agriconnect.trade.infrastructure.OrderRepository;
import tg.agriconnect.trade.infrastructure.OrderStatusChangeRepository;

/** API publique du module trade pour les autres modules (messagerie ADR 0011, confiance ADR 0012). */
@Service
public class TradeLookup {

    /**
     * Commande vue par un autre module.
     *
     * @param completed reçue et paiement confirmé
     * @param endedAt date de fin (terminée ou annulée) ; {@code null} si elle est en cours
     */
    public record OrderFacts(
            UUID id,
            UUID buyerId,
            UUID sellerId,
            UUID productId,
            long totalXof,
            String status,
            boolean completed,
            boolean cancelled,
            Instant endedAt) {

        public boolean isParty(UUID userId) {
            return buyerId.equals(userId) || sellerId.equals(userId);
        }

        public UUID otherParty(UUID userId) {
            return buyerId.equals(userId) ? sellerId : buyerId;
        }
    }

    private final NegotiationRepository negotiations;
    private final OrderRepository orders;
    private final OrderStatusChangeRepository orderHistory;

    TradeLookup(NegotiationRepository negotiations, OrderRepository orders, OrderStatusChangeRepository orderHistory) {
        this.negotiations = negotiations;
        this.orders = orders;
        this.orderHistory = orderHistory;
    }

    /** {@code sellerId} a ouvert (ou reçu) une négociation sur cette demande d'achat. */
    @Transactional(readOnly = true)
    public boolean hasNegotiation(UUID purchaseRequestId, UUID sellerId) {
        return negotiations.existsByPurchaseRequestIdAndSellerId(purchaseRequestId, sellerId);
    }

    /** Commande dont {@code viewer} est partie ({@code 404 ORDER_NOT_FOUND} sinon). */
    @Transactional(readOnly = true)
    public OrderFacts orderFor(UUID viewer, UUID orderId) {
        return order(orderId)
                .filter(facts -> facts.isParty(viewer))
                .orElseThrow(() -> new BusinessException(TradeErrorCode.ORDER_NOT_FOUND, "Commande introuvable"));
    }

    @Transactional(readOnly = true)
    public Optional<OrderFacts> order(UUID orderId) {
        return orders.findById(orderId).map(this::facts);
    }

    private OrderFacts facts(Order order) {
        OrderStatus status = order.getStatus();
        boolean ended = status == OrderStatus.COMPLETED || status == OrderStatus.CANCELLED;
        return new OrderFacts(
                order.getId(),
                order.getBuyerId(),
                order.getSellerId(),
                order.getProductId(),
                order.getTotalXof(),
                status.name(),
                status == OrderStatus.COMPLETED,
                status == OrderStatus.CANCELLED,
                ended ? orderHistory.reachedAt(order.getId(), status) : null);
    }
}
