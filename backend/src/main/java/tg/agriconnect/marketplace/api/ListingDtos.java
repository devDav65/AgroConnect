package tg.agriconnect.marketplace.api;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import tg.agriconnect.marketplace.application.ListingDraft;
import tg.agriconnect.marketplace.application.ListingView;
import tg.agriconnect.marketplace.domain.ListingStatus;
import tg.agriconnect.marketplace.domain.ListingTerms;
import tg.agriconnect.storage.MediaUrls;

final class ListingDtos {

    private ListingDtos() {}

    static final String QUANTITY_REGEX = "^(?!0+(\\.0+)?$)\\d{1,11}(\\.\\d{1,3})?$";
    static final String CODE_REGEX = "^[A-Z][A-Z0-9_]{0,47}$";
    static final long MAX_PRICE_XOF = 1_000_000_000_000L;

    @Schema(description = "Point WGS 84")
    record GeoPointDto(
            @Schema(example = "7.5333") @NotNull @DecimalMin("-90") @DecimalMax("90")
            Double latitude,

            @Schema(example = "1.1333") @NotNull @DecimalMin("-180") @DecimalMax("180")
            Double longitude) {

        ListingDraft.GeoPoint toDomain() {
            return new ListingDraft.GeoPoint(latitude, longitude);
        }
    }

    /** Champs communs à la création et à la modification. */
    record ListingFields(
            @Schema(example = "MAIZE") @NotNull @Pattern(regexp = CODE_REGEX)
            String productCode,

            @Size(max = 1000) String description,

            @Schema(description = "Quantité, 3 décimales au plus", example = "50")
            @NotNull
            @Pattern(regexp = QUANTITY_REGEX)
            String quantity,

            @Schema(example = "BAG_100KG") @NotNull @Pattern(regexp = CODE_REGEX)
            String unitCode,

            @Schema(description = "Prix demandé par unité, FCFA", example = "25000")
            @NotNull
            @Min(1)
            @Max(MAX_PRICE_XOF)
            Long priceXof,

            @NotNull Boolean negotiable,
            @NotNull LocalDate availableFrom,

            @Schema(description = "Absent : l'annonce expire après 60 jours")
            LocalDate availableUntil,

            @Schema(example = "PLATEAUX") @NotNull @Pattern(regexp = CODE_REGEX)
            String regionCode,

            @Schema(description = "Village, marché…", example = "Atakpamé") @Size(max = 100)
            String locality,

            @Schema(description = "Point exact, jamais montré aux autres utilisateurs") @Valid
            GeoPointDto location,

            @Schema(description = "Photos confirmées, dans l'ordre d'affichage")
            @NotEmpty
            @Size(max = ListingTerms.MAX_PHOTOS)
            List<@NotNull UUID> photoIds) {

        ListingDraft toDraft() {
            return new ListingDraft(
                    productCode,
                    description,
                    new BigDecimal(quantity),
                    unitCode,
                    priceXof,
                    negotiable,
                    availableFrom,
                    availableUntil,
                    regionCode,
                    locality,
                    location == null ? null : location.toDomain(),
                    photoIds);
        }
    }

    record CreateListingRequest(
            @Schema(description = "UUID généré par le client (création hors ligne) ; sinon attribué par le serveur")
            UUID id,

            @NotNull @Valid ListingFields listing) {}

    record UpdateListingRequest(
            @NotNull @Valid ListingFields listing, @NotNull Long version) {}

    record SellerDto(UUID id, String displayName, boolean verified) {}

    record PhotoDto(UUID id, int width, int height, String displayUrl, String thumbnailUrl, Instant expiresAt) {

        static PhotoDto from(MediaUrls urls) {
            return new PhotoDto(
                    urls.id(),
                    urls.width(),
                    urls.height(),
                    urls.displayUrl().toString(),
                    urls.thumbnailUrl().toString(),
                    urls.expiresAt());
        }
    }

    @Schema(
            description = "Annonce. location : seulement pour le vendeur ; distanceKm : seulement si la position de"
                    + " l'acheteur est fournie.")
    record ListingResponse(
            UUID id,
            SellerDto seller,
            String productCode,
            String categoryCode,
            String description,
            @Schema(example = "50.000") String quantity,
            String unitCode,

            @Schema(description = "Quantité en kg si l'unité a une conversion fiable", example = "5000.000")
            String quantityBaseKg,

            long priceXof,
            boolean negotiable,
            LocalDate availableFrom,
            LocalDate availableUntil,
            String regionCode,
            String locality,
            GeoPointDto location,
            Integer distanceKm,
            List<PhotoDto> photos,
            ListingStatus status,
            Instant publishedAt,
            Instant expiresAt,
            Instant updatedAt,
            long version,
            boolean mine,

            @Schema(description = "Motif du retrait par la modération (statut REMOVED), pour le vendeur seulement")
            String removalReason) {

        static ListingResponse from(ListingView view) {
            return new ListingResponse(
                    view.id(),
                    new SellerDto(
                            view.seller().id(),
                            view.seller().displayName(),
                            view.seller().verified()),
                    view.productCode(),
                    view.categoryCode(),
                    view.description(),
                    quantity(view.quantity()),
                    view.unitCode(),
                    quantity(view.quantityBaseKg()),
                    view.priceXof(),
                    view.negotiable(),
                    view.availableFrom(),
                    view.availableUntil(),
                    view.regionCode(),
                    view.locality(),
                    view.location() == null
                            ? null
                            : new GeoPointDto(
                                    view.location().latitude(), view.location().longitude()),
                    view.distanceKm(),
                    view.photos().stream().map(PhotoDto::from).toList(),
                    view.status(),
                    view.publishedAt(),
                    view.expiresAt(),
                    view.updatedAt(),
                    view.version(),
                    view.mine(),
                    view.removalReason());
        }

        private static String quantity(BigDecimal value) {
            return value == null
                    ? null
                    : value.setScale(ListingTerms.QUANTITY_SCALE, java.math.RoundingMode.UNNECESSARY)
                            .toPlainString();
        }
    }
}
