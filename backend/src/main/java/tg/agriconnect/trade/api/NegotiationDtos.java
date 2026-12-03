package tg.agriconnect.trade.api;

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
import java.util.List;
import java.util.UUID;
import tg.agriconnect.trade.application.NegotiationView;
import tg.agriconnect.trade.application.NegotiationView.OfferView;
import tg.agriconnect.trade.application.Party;
import tg.agriconnect.trade.application.ViewerRole;
import tg.agriconnect.trade.domain.NegotiationStatus;
import tg.agriconnect.trade.domain.OfferTerms;

final class NegotiationDtos {

    private NegotiationDtos() {}

    static final String QUANTITY_REGEX = "^(?!0+(\\.0+)?$)\\d{1,11}(\\.\\d{1,3})?$";
    static final long MAX_PRICE_XOF = 1_000_000_000_000L;

    @Schema(description = "Offre : quantité dans l'unité de l'annonce, prix proposé par unité")
    record OfferFields(
            @Schema(description = "Quantité, 3 décimales au plus", example = "20")
            @NotNull
            @Pattern(regexp = QUANTITY_REGEX)
            String quantity,

            @Schema(description = "Prix proposé par unité, FCFA", example = "23500")
            @NotNull
            @Min(1)
            @Max(MAX_PRICE_XOF)
            Long unitPriceXof,

            @Schema(description = "Date de livraison (aujourd'hui à un an), facultative")
            LocalDate deliveryDate,

            @Size(max = OfferTerms.NOTE_MAX_LENGTH) String note) {

        OfferTerms toTerms() {
            return new OfferTerms(new BigDecimal(quantity), unitPriceXof, deliveryDate, note);
        }
    }

    @Schema(
            description = "Ouvrir une négociation : sur une demande ciblée acceptée (listingId facultatif), ou sur un"
                    + " besoin ouvert (listingId : une annonce de l'appelant du même produit).")
    record OpenNegotiationRequest(
            @Schema(description = "UUID généré par le client ; sinon attribué par le serveur")
            UUID id,

            @NotNull UUID purchaseRequestId,
            UUID listingId,
            @NotNull @Valid OfferFields offer) {}

    record CounterOfferRequest(
            @NotNull @Valid OfferFields offer, @NotNull Long version) {}

    record VersionRequest(@NotNull Long version) {}

    @Schema(description = "Partie : nom affiché seulement, jamais le numéro")
    record PartyDto(UUID id, String displayName, boolean verified) {

        static PartyDto from(Party party) {
            return new PartyDto(party.id(), party.displayName(), party.verified());
        }
    }

    @Schema(description = "Offre. author : BUYER ou SELLER. totalXof : quantité × prix, arrondi au franc.")
    record OfferDto(
            UUID id,
            int sequence,
            ViewerRole author,
            @Schema(example = "20.000") String quantity,
            String quantityBaseKg,
            long unitPriceXof,
            long totalXof,
            LocalDate deliveryDate,
            String note,
            Instant createdAt) {

        static OfferDto from(OfferView view) {
            return view == null
                    ? null
                    : new OfferDto(
                            view.id(),
                            view.sequence(),
                            view.author(),
                            decimal(view.quantity()),
                            decimal(view.quantityBaseKg()),
                            view.unitPriceXof(),
                            view.totalXof(),
                            view.deliveryDate(),
                            view.note(),
                            view.createdAt());
        }
    }

    @Schema(
            description = "Négociation. offers : toutes les offres (fiche) ou vide (liste) ; yourTurn : le lecteur"
                    + " peut répondre ; orderId : commande issue d'une négociation conclue.")
    record NegotiationResponse(
            UUID id,
            NegotiationStatus status,
            UUID purchaseRequestId,
            UUID listingId,
            PartyDto buyer,
            PartyDto seller,
            String productCode,
            String categoryCode,
            String unitCode,
            List<OfferDto> offers,
            OfferDto lastOffer,
            boolean yourTurn,
            UUID orderId,
            Instant createdAt,
            Instant expiresAt,
            Instant endedAt,
            Instant updatedAt,
            long version,
            ViewerRole viewerRole) {

        static NegotiationResponse from(NegotiationView view) {
            return new NegotiationResponse(
                    view.id(),
                    view.status(),
                    view.purchaseRequestId(),
                    view.listingId(),
                    PartyDto.from(view.buyer()),
                    PartyDto.from(view.seller()),
                    view.productCode(),
                    view.categoryCode(),
                    view.unitCode(),
                    view.offers().stream().map(OfferDto::from).toList(),
                    OfferDto.from(view.lastOffer()),
                    view.yourTurn(),
                    view.orderId(),
                    view.createdAt(),
                    view.expiresAt(),
                    view.endedAt(),
                    view.updatedAt(),
                    view.version(),
                    view.viewerRole());
        }
    }

    static String decimal(BigDecimal value) {
        return value == null
                ? null
                : value.setScale(3, RoundingMode.UNNECESSARY).toPlainString();
    }
}
