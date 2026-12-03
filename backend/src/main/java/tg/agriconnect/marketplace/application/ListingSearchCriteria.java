package tg.agriconnect.marketplace.application;

import java.math.BigDecimal;
import java.time.LocalDate;
import tg.agriconnect.marketplace.application.ListingDraft.GeoPoint;

/**
 * Critères de recherche publique (tous facultatifs). {@code near} : position de l'acheteur, pour
 * la distance, le rayon et le tri par distance.
 */
public record ListingSearchCriteria(
        String text,
        String categoryCode,
        String productCode,
        String regionCode,
        Long minPriceXof,
        Long maxPriceXof,
        BigDecimal minQuantityKg,
        LocalDate availableBy,
        GeoPoint near,
        Integer radiusKm) {}
