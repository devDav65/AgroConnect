package tg.agriconnect.marketplace.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.locationtech.jts.geom.Point;
import tg.agriconnect.common.error.BusinessException;

/**
 * Contenu modifiable d'une annonce, déjà résolu contre le catalogue (produit actif, unité et
 * son facteur kg, région existante) et contre le stockage (photos prêtes du vendeur).
 */
public record ListingTerms(
        UUID productId,
        String description,
        BigDecimal quantity,
        String unitCode,
        BigDecimal kgFactor,
        long priceXof,
        boolean negotiable,
        LocalDate availableFrom,
        LocalDate availableUntil,
        String regionCode,
        String locality,
        Point location,
        List<UUID> photoIds) {

    public static final int QUANTITY_SCALE = 3;
    public static final int MAX_PHOTOS = 5;
    /** Annonce sans date de fin : expire après ce délai (le vendeur peut la prolonger). */
    public static final int DEFAULT_VALIDITY_DAYS = 60;
    /** Fenêtre maximale entre aujourd'hui et le début, et entre le début et la fin. */
    public static final int MAX_HORIZON_DAYS = 366;

    public ListingTerms {
        Objects.requireNonNull(productId, "productId");
        Objects.requireNonNull(quantity, "quantity");
        Objects.requireNonNull(unitCode, "unitCode");
        Objects.requireNonNull(availableFrom, "availableFrom");
        Objects.requireNonNull(regionCode, "regionCode");
        photoIds = List.copyOf(photoIds);
        if (photoIds.isEmpty()
                || photoIds.size() > MAX_PHOTOS
                || Set.copyOf(photoIds).size() != photoIds.size()) {
            throw new BusinessException(MarketplaceErrorCode.LISTING_PHOTOS_INVALID, "1 à 5 photos distinctes");
        }
    }

    /** Quantité en kg (3 décimales), absente si l'unité n'a pas de conversion fiable. */
    public BigDecimal quantityBase() {
        return kgFactor == null ? null : quantity.multiply(kgFactor).setScale(QUANTITY_SCALE, RoundingMode.HALF_UP);
    }

    /**
     * Vérifie les dates par rapport à aujourd'hui (heure de Lomé = UTC) et calcule l'expiration :
     * fin de la journée {@code availableUntil}, ou {@value #DEFAULT_VALIDITY_DAYS} jours.
     */
    public Instant expiresAt(Instant now) {
        LocalDate today = LocalDate.ofInstant(now, ZoneOffset.UTC);
        if (availableFrom.isAfter(today.plusDays(MAX_HORIZON_DAYS))) {
            throw invalidAvailability("Début de disponibilité à plus d'un an");
        }
        if (availableUntil == null) {
            return now.plus(java.time.Duration.ofDays(DEFAULT_VALIDITY_DAYS));
        }
        if (availableUntil.isBefore(availableFrom)) {
            throw invalidAvailability("Fin avant le début");
        }
        if (availableUntil.isBefore(today)) {
            throw invalidAvailability("Fin de disponibilité passée");
        }
        if (availableUntil.isAfter(availableFrom.plusDays(MAX_HORIZON_DAYS))) {
            throw invalidAvailability("Disponibilité de plus d'un an");
        }
        return availableUntil.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    private static BusinessException invalidAvailability(String message) {
        return new BusinessException(MarketplaceErrorCode.LISTING_AVAILABILITY_INVALID, message);
    }
}
