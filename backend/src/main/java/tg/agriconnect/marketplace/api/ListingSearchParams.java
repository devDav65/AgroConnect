package tg.agriconnect.marketplace.api;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import tg.agriconnect.marketplace.application.ListingDraft.GeoPoint;
import tg.agriconnect.marketplace.application.ListingSearchCriteria;

/** Paramètres de recherche ({@code ?q=&regionCode=…}), tous facultatifs. */
record ListingSearchParams(
        @Schema(description = "Texte libre : produit, catégorie, description, lieu (sans accents, tolère les fautes)")
        @Size(min = 2, max = 100)
        String q,

        @Pattern(regexp = ListingDtos.CODE_REGEX) String categoryCode,
        @Pattern(regexp = ListingDtos.CODE_REGEX) String productCode,
        @Pattern(regexp = ListingDtos.CODE_REGEX) String regionCode,

        @Schema(description = "Prix demandé minimum par unité, FCFA") @Min(0) @Max(ListingDtos.MAX_PRICE_XOF)
        Long minPriceXof,

        @Min(0) @Max(ListingDtos.MAX_PRICE_XOF) Long maxPriceXof,

        @Schema(description = "Quantité minimale en kg (annonces avec conversion fiable seulement)")
        @DecimalMin("0")
        @Digits(integer = 14, fraction = 3)
        BigDecimal minQuantityKg,

        @Schema(description = "Disponible au plus tard à cette date")
        LocalDate availableBy,

        @Schema(description = "Position de l'acheteur (avec longitude) : distance arrondie au km")
        @DecimalMin("-90")
        @DecimalMax("90")
        Double latitude,

        @DecimalMin("-180") @DecimalMax("180") Double longitude,

        @Schema(description = "Rayon autour de la position, en km") @Min(1) @Max(500)
        Integer radiusKm) {

    @AssertTrue(message = "latitude et longitude vont ensemble")
    @Schema(hidden = true)
    boolean isPositionComplete() {
        return (latitude == null) == (longitude == null);
    }

    ListingSearchCriteria toCriteria() {
        return new ListingSearchCriteria(
                q == null || q.isBlank() ? null : q.strip(),
                categoryCode,
                productCode,
                regionCode,
                minPriceXof,
                maxPriceXof,
                minQuantityKg,
                availableBy,
                latitude == null || longitude == null ? null : new GeoPoint(latitude, longitude),
                radiusKm);
    }
}
