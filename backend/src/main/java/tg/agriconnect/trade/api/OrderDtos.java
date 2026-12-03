package tg.agriconnect.trade.api;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import tg.agriconnect.trade.api.NegotiationDtos.PartyDto;
import tg.agriconnect.trade.application.OrderView;
import tg.agriconnect.trade.application.ViewerRole;
import tg.agriconnect.trade.domain.Order;
import tg.agriconnect.trade.domain.OrderEvent;
import tg.agriconnect.trade.domain.OrderStatus;
import tg.agriconnect.trade.domain.PaymentStatus;

final class OrderDtos {

    private OrderDtos() {}

    record AcceptOfferRequest(
            @NotNull UUID offerId, @NotNull Long version) {}

    record CancelOrderRequest(
            @Schema(description = "Motif, visible de l'autre partie")
            @NotBlank
            @Size(max = Order.CANCEL_REASON_MAX_LENGTH)
            String reason,

            @NotNull Long version) {}

    record StepDto(OrderEvent event, ViewerRole by, Instant at) {}

    @Schema(
            description = "Commande. unitPriceXof et totalXof : prix OBTENU (distinct du prix demandé et du prix"
                    + " proposé). Paiement hors plateforme : déclaré par l'acheteur, confirmé par le vendeur.")
    record OrderResponse(
            UUID id,
            UUID negotiationId,
            UUID listingId,
            PartyDto buyer,
            PartyDto seller,
            String productCode,
            String categoryCode,
            @Schema(example = "20.000") String quantity,
            String unitCode,
            String quantityBaseKg,
            long unitPriceXof,
            long totalXof,
            LocalDate deliveryDate,
            OrderStatus status,
            PaymentStatus paymentStatus,
            String cancelReason,
            ViewerRole cancelledBy,

            @Schema(description = "Événements (fiche seulement)")
            List<StepDto> history,

            Instant createdAt,
            Instant updatedAt,
            long version,
            ViewerRole viewerRole) {

        static OrderResponse from(OrderView view) {
            return new OrderResponse(
                    view.id(),
                    view.negotiationId(),
                    view.listingId(),
                    PartyDto.from(view.buyer()),
                    PartyDto.from(view.seller()),
                    view.productCode(),
                    view.categoryCode(),
                    NegotiationDtos.decimal(view.quantity()),
                    view.unitCode(),
                    NegotiationDtos.decimal(view.quantityBaseKg()),
                    view.unitPriceXof(),
                    view.totalXof(),
                    view.deliveryDate(),
                    view.status(),
                    view.paymentStatus(),
                    view.cancelReason(),
                    view.cancelledBy(),
                    view.history().stream()
                            .map(step -> new StepDto(step.event(), step.by(), step.at()))
                            .toList(),
                    view.createdAt(),
                    view.updatedAt(),
                    view.version(),
                    view.viewerRole());
        }
    }
}
