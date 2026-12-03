package tg.agriconnect.marketplace.application;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Contenu d'une annonce tel que saisi (codes du catalogue, coordonnées facultatives). */
public record ListingDraft(
        String productCode,
        String description,
        BigDecimal quantity,
        String unitCode,
        long priceXof,
        boolean negotiable,
        LocalDate availableFrom,
        LocalDate availableUntil,
        String regionCode,
        String locality,
        GeoPoint location,
        List<UUID> photoIds) {

    /** WGS 84. */
    public record GeoPoint(double latitude, double longitude) {}
}
