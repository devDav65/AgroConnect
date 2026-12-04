package tg.agriconnect.marketplace.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import tg.agriconnect.marketplace.application.ListingDraft.GeoPoint;
import tg.agriconnect.marketplace.domain.ListingStatus;
import tg.agriconnect.storage.MediaUrls;

/**
 * Annonce prête à afficher. {@code location} (point exact) n'est renseigné que pour le vendeur ;
 * {@code distanceKm} (arrondie au km) seulement quand l'acheteur a donné sa position ;
 * {@code removalReason} (retrait par la modération) seulement pour le vendeur.
 */
public record ListingView(
        UUID id,
        Seller seller,
        String productCode,
        String categoryCode,
        String description,
        BigDecimal quantity,
        String unitCode,
        BigDecimal quantityBaseKg,
        long priceXof,
        boolean negotiable,
        LocalDate availableFrom,
        LocalDate availableUntil,
        String regionCode,
        String locality,
        GeoPoint location,
        Integer distanceKm,
        List<MediaUrls> photos,
        ListingStatus status,
        Instant publishedAt,
        Instant expiresAt,
        Instant updatedAt,
        Long version,
        boolean mine,
        String removalReason) {

    public record Seller(UUID id, String displayName, boolean verified) {}
}
