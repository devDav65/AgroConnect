package tg.agriconnect.trade.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import tg.agriconnect.trade.domain.NegotiationStatus;

/**
 * Négociation vue par une de ses parties.
 *
 * @param offers toutes les offres (fiche) ; seulement la dernière dans une liste
 * @param yourTurn le lecteur peut répondre (contre-offre ou acceptation)
 * @param orderId commande issue de la négociation conclue
 */
public record NegotiationView(
        UUID id,
        NegotiationStatus status,
        UUID purchaseRequestId,
        UUID listingId,
        Party buyer,
        Party seller,
        String productCode,
        String categoryCode,
        String unitCode,
        List<OfferView> offers,
        OfferView lastOffer,
        boolean yourTurn,
        UUID orderId,
        Instant createdAt,
        Instant expiresAt,
        Instant endedAt,
        Instant updatedAt,
        long version,
        ViewerRole viewerRole) {

    public record OfferView(
            UUID id,
            int sequence,
            ViewerRole author,
            BigDecimal quantity,
            BigDecimal quantityBaseKg,
            long unitPriceXof,
            long totalXof,
            LocalDate deliveryDate,
            String note,
            Instant createdAt) {}
}
