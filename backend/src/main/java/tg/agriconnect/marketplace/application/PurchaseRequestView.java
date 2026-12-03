package tg.agriconnect.marketplace.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import tg.agriconnect.marketplace.domain.PurchaseRequestKind;
import tg.agriconnect.marketplace.domain.PurchaseRequestStatus;

/** Demande d'achat telle que le lecteur peut la voir (jamais de numéro de téléphone). */
public record PurchaseRequestView(
        UUID id,
        PurchaseRequestKind kind,
        PurchaseRequestStatus status,
        Party buyer,
        UUID listingId,
        Party seller,
        String productCode,
        String categoryCode,
        BigDecimal quantity,
        String unitCode,
        BigDecimal quantityBaseKg,
        Long proposedPriceXof,
        LocalDate neededBy,
        String regionCode,
        String message,
        Instant createdAt,
        Instant expiresAt,
        Instant updatedAt,
        long version,
        Role viewerRole) {

    public record Party(UUID id, String displayName, boolean verified) {}

    /** Place du lecteur : acheteur, vendeur ciblé, ou producteur qui consulte un besoin ouvert. */
    public enum Role {
        BUYER,
        SELLER,
        PRODUCER
    }
}
