package tg.agriconnect.marketplace.api;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import tg.agriconnect.marketplace.application.PurchaseRequestDraft;
import tg.agriconnect.marketplace.application.PurchaseRequestView;
import tg.agriconnect.marketplace.domain.PurchaseRequest;
import tg.agriconnect.marketplace.domain.PurchaseRequestKind;
import tg.agriconnect.marketplace.domain.PurchaseRequestStatus;

final class PurchaseRequestDtos {

    private PurchaseRequestDtos() {}

    @Schema(
            description = "Demande d'achat. Avec listingId : demande ciblée au vendeur de l'annonce (productCode"
                    + " ignoré). Sans listingId : besoin ouvert (productCode et regionCode obligatoires).")
    record PurchaseRequestFields(
            UUID listingId,

            @Schema(example = "MAIZE") @Pattern(regexp = ListingDtos.CODE_REGEX)
            String productCode,

            @Schema(description = "Quantité, 3 décimales au plus", example = "20")
            @NotNull
            @Pattern(regexp = ListingDtos.QUANTITY_REGEX)
            String quantity,

            @Schema(example = "BAG_100KG") @NotNull @Pattern(regexp = ListingDtos.CODE_REGEX)
            String unitCode,

            @Schema(description = "Prix proposé par unité, FCFA (facultatif)", example = "23000")
            @Min(1)
            @Max(ListingDtos.MAX_PRICE_XOF)
            Long proposedPriceXof,

            @Schema(description = "Date souhaitée (aujourd'hui à un an) ; absente : 30 jours")
            LocalDate neededBy,

            @Schema(description = "Région de livraison", example = "MARITIME") @Pattern(regexp = ListingDtos.CODE_REGEX)
            String regionCode,

            @Size(max = PurchaseRequest.MESSAGE_MAX_LENGTH) String message) {

        PurchaseRequestDraft toDraft() {
            return new PurchaseRequestDraft(
                    listingId,
                    productCode,
                    new BigDecimal(quantity),
                    unitCode,
                    proposedPriceXof,
                    neededBy,
                    regionCode,
                    message);
        }
    }

    record CreatePurchaseRequestRequest(
            @Schema(description = "UUID généré par le client ; sinon attribué par le serveur")
            UUID id,

            @NotNull @Valid PurchaseRequestFields request) {}

    @Schema(description = "Partie d'une demande : nom affiché seulement, jamais le numéro")
    record PartyDto(UUID id, String displayName, boolean verified) {

        static PartyDto from(PurchaseRequestView.Party party) {
            return party == null ? null : new PartyDto(party.id(), party.displayName(), party.verified());
        }
    }

    @Schema(description = "Demande d'achat. viewerRole : place du lecteur (BUYER, SELLER ou PRODUCER).")
    record PurchaseRequestResponse(
            UUID id,
            PurchaseRequestKind kind,
            PurchaseRequestStatus status,
            PartyDto buyer,
            UUID listingId,
            PartyDto seller,
            String productCode,
            String categoryCode,
            @Schema(example = "20.000") String quantity,
            String unitCode,

            @Schema(description = "Quantité en kg si l'unité a une conversion fiable")
            String quantityBaseKg,

            @Schema(description = "Prix proposé par unité, FCFA")
            Long proposedPriceXof,

            LocalDate neededBy,
            String regionCode,
            String message,
            Instant createdAt,
            Instant expiresAt,
            Instant updatedAt,
            long version,
            PurchaseRequestView.Role viewerRole) {

        static PurchaseRequestResponse from(PurchaseRequestView view) {
            return new PurchaseRequestResponse(
                    view.id(),
                    view.kind(),
                    view.status(),
                    PartyDto.from(view.buyer()),
                    view.listingId(),
                    PartyDto.from(view.seller()),
                    view.productCode(),
                    view.categoryCode(),
                    quantity(view.quantity()),
                    view.unitCode(),
                    quantity(view.quantityBaseKg()),
                    view.proposedPriceXof(),
                    view.neededBy(),
                    view.regionCode(),
                    view.message(),
                    view.createdAt(),
                    view.expiresAt(),
                    view.updatedAt(),
                    view.version(),
                    view.viewerRole());
        }

        private static String quantity(BigDecimal value) {
            return value == null
                    ? null
                    : value.setScale(3, RoundingMode.UNNECESSARY).toPlainString();
        }
    }
}
