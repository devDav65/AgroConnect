package tg.agriconnect.trade.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import tg.agriconnect.common.domain.UuidV7;

/** Ligne de l'historique d'une commande : événement, état après l'événement, auteur, date. */
@Entity
@Table(name = "order_status_history")
public class OrderStatusChange {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "order_id", nullable = false, updatable = false)
    private UUID orderId;

    @Enumerated(EnumType.STRING)
    @Column(name = "event", nullable = false, length = 24, updatable = false)
    private OrderEvent event;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16, updatable = false)
    private OrderStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", nullable = false, length = 16, updatable = false)
    private PaymentStatus paymentStatus;

    @Column(name = "changed_by", updatable = false)
    private UUID changedBy;

    @Column(name = "changed_at", nullable = false, updatable = false)
    private Instant changedAt;

    protected OrderStatusChange() {}

    public OrderStatusChange(Order order, OrderEvent event, UUID changedBy, Instant changedAt) {
        this.id = UuidV7.randomUuid();
        this.orderId = order.getId();
        this.event = event;
        this.status = order.getStatus();
        this.paymentStatus = order.getPaymentStatus();
        this.changedBy = changedBy;
        this.changedAt = changedAt;
    }

    public OrderEvent getEvent() {
        return event;
    }

    public UUID getChangedBy() {
        return changedBy;
    }

    public Instant getChangedAt() {
        return changedAt;
    }
}
