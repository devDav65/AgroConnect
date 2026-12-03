package tg.agriconnect.trade.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import tg.agriconnect.trade.domain.OrderEvent;
import tg.agriconnect.trade.domain.OrderStatus;
import tg.agriconnect.trade.domain.PaymentStatus;

/**
 * Commande vue par une de ses parties. {@code unitPriceXof} et {@code totalXof} : prix obtenu.
 *
 * @param history événements (fiche seulement ; vide dans une liste)
 */
public record OrderView(
        UUID id,
        UUID negotiationId,
        UUID listingId,
        Party buyer,
        Party seller,
        String productCode,
        String categoryCode,
        BigDecimal quantity,
        String unitCode,
        BigDecimal quantityBaseKg,
        long unitPriceXof,
        long totalXof,
        LocalDate deliveryDate,
        OrderStatus status,
        PaymentStatus paymentStatus,
        String cancelReason,
        ViewerRole cancelledBy,
        List<Step> history,
        Instant createdAt,
        Instant updatedAt,
        long version,
        ViewerRole viewerRole) {

    /** Événement de l'historique ; {@code by} absent pour un changement automatique. */
    public record Step(OrderEvent event, ViewerRole by, Instant at) {}
}
