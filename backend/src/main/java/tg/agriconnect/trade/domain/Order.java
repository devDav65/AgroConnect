package tg.agriconnect.trade.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import tg.agriconnect.common.domain.BaseEntity;
import tg.agriconnect.common.domain.UuidV7;
import tg.agriconnect.common.error.BusinessException;

/**
 * Commande issue d'une offre acceptée (ADR 0010). {@code unitPriceXof} est le prix OBTENU, distinct
 * du prix demandé (annonce) et du prix proposé (demande, offres). Le paiement se fait hors
 * plateforme : il est seulement déclaré par l'acheteur puis confirmé par le vendeur.
 */
@Entity
@Table(name = "orders")
public class Order extends BaseEntity {

    public static final int CANCEL_REASON_MAX_LENGTH = 300;

    @Column(name = "negotiation_id", nullable = false, updatable = false)
    private UUID negotiationId;

    @Column(name = "offer_id", nullable = false, updatable = false)
    private UUID offerId;

    @Column(name = "listing_id", nullable = false, updatable = false)
    private UUID listingId;

    @Column(name = "buyer_id", nullable = false, updatable = false)
    private UUID buyerId;

    @Column(name = "seller_id", nullable = false, updatable = false)
    private UUID sellerId;

    @Column(name = "product_id", nullable = false, updatable = false)
    private UUID productId;

    @Column(name = "quantity", nullable = false, precision = 14, scale = 3, updatable = false)
    private BigDecimal quantity;

    @Column(name = "unit_code", nullable = false, length = 32, updatable = false)
    private String unitCode;

    @Column(name = "quantity_base", precision = 20, scale = 3, updatable = false)
    private BigDecimal quantityBase;

    @Column(name = "unit_price_xof", nullable = false, updatable = false)
    private long unitPriceXof;

    @Column(name = "total_xof", nullable = false, updatable = false)
    private long totalXof;

    @Column(name = "delivery_date", updatable = false)
    private LocalDate deliveryDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private OrderStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", nullable = false, length = 16)
    private PaymentStatus paymentStatus;

    @Column(name = "cancel_reason", length = CANCEL_REASON_MAX_LENGTH)
    private String cancelReason;

    @Column(name = "cancelled_by")
    private UUID cancelledBy;

    protected Order() {}

    /** Commande confirmée par l'acceptation de {@code offer} dans {@code negotiation}. */
    public Order(Negotiation negotiation, Offer offer) {
        super(UuidV7.randomUuid());
        this.negotiationId = negotiation.getId();
        this.offerId = offer.getId();
        this.listingId = negotiation.getListingId();
        this.buyerId = negotiation.getBuyerId();
        this.sellerId = negotiation.getSellerId();
        this.productId = negotiation.getProductId();
        this.unitCode = negotiation.getUnitCode();
        this.quantity = offer.getQuantity();
        this.quantityBase = offer.getQuantityBase();
        this.unitPriceXof = offer.getUnitPriceXof();
        this.totalXof = offer.totalXof();
        this.deliveryDate = offer.getDeliveryDate();
        this.status = OrderStatus.CONFIRMED;
        this.paymentStatus = PaymentStatus.NONE;
    }

    public boolean isParty(UUID userId) {
        return buyerId.equals(userId) || sellerId.equals(userId);
    }

    /** Le vendeur déclare la livraison. */
    public OrderEvent deliver(UUID actor) {
        requireSeller(actor);
        requireStatus(OrderStatus.CONFIRMED);
        status = OrderStatus.DELIVERED;
        return OrderEvent.DELIVERED;
    }

    /** L'acheteur confirme la réception. */
    public OrderEvent receive(UUID actor) {
        requireBuyer(actor);
        requireStatus(OrderStatus.DELIVERED);
        status = OrderStatus.RECEIVED;
        completeIfDone();
        return OrderEvent.RECEIVED;
    }

    /** L'acheteur déclare avoir payé (hors plateforme). */
    public OrderEvent declarePayment(UUID actor) {
        requireBuyer(actor);
        if (status == OrderStatus.CANCELLED || status == OrderStatus.COMPLETED || paymentStatus != PaymentStatus.NONE) {
            throw conflict();
        }
        paymentStatus = PaymentStatus.DECLARED;
        return OrderEvent.PAYMENT_DECLARED;
    }

    /** Le vendeur confirme avoir reçu le paiement. */
    public OrderEvent confirmPayment(UUID actor) {
        requireSeller(actor);
        if (status == OrderStatus.CANCELLED || paymentStatus != PaymentStatus.DECLARED) {
            throw conflict();
        }
        paymentStatus = PaymentStatus.CONFIRMED;
        completeIfDone();
        return OrderEvent.PAYMENT_CONFIRMED;
    }

    /** Annulation par l'une ou l'autre partie, tant que rien n'est livré ni le paiement confirmé. */
    public OrderEvent cancel(UUID actor, String reason) {
        if (!isParty(actor)) {
            throw new IllegalArgumentException("Pas une partie");
        }
        requireStatus(OrderStatus.CONFIRMED);
        if (paymentStatus == PaymentStatus.CONFIRMED) {
            throw conflict();
        }
        status = OrderStatus.CANCELLED;
        cancelReason = reason.strip();
        cancelledBy = actor;
        return OrderEvent.CANCELLED;
    }

    private void completeIfDone() {
        if (status == OrderStatus.RECEIVED && paymentStatus == PaymentStatus.CONFIRMED) {
            status = OrderStatus.COMPLETED;
        }
    }

    private void requireStatus(OrderStatus expected) {
        if (status != expected) {
            throw conflict();
        }
    }

    private void requireBuyer(UUID actor) {
        if (!buyerId.equals(actor)) {
            throw notAllowed();
        }
    }

    private void requireSeller(UUID actor) {
        if (!sellerId.equals(actor)) {
            throw notAllowed();
        }
    }

    private BusinessException conflict() {
        return new BusinessException(
                TradeErrorCode.ORDER_STATUS_CONFLICT, "Statut : " + status + ", paiement : " + paymentStatus);
    }

    private static BusinessException notAllowed() {
        return new BusinessException(TradeErrorCode.ORDER_NOT_ALLOWED, "Action réservée à l'autre partie");
    }

    public UUID getNegotiationId() {
        return negotiationId;
    }

    public UUID getOfferId() {
        return offerId;
    }

    public UUID getListingId() {
        return listingId;
    }

    public UUID getBuyerId() {
        return buyerId;
    }

    public UUID getSellerId() {
        return sellerId;
    }

    public UUID getProductId() {
        return productId;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public String getUnitCode() {
        return unitCode;
    }

    public BigDecimal getQuantityBase() {
        return quantityBase;
    }

    public long getUnitPriceXof() {
        return unitPriceXof;
    }

    public long getTotalXof() {
        return totalXof;
    }

    public LocalDate getDeliveryDate() {
        return deliveryDate;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public PaymentStatus getPaymentStatus() {
        return paymentStatus;
    }

    public String getCancelReason() {
        return cancelReason;
    }

    public UUID getCancelledBy() {
        return cancelledBy;
    }
}
