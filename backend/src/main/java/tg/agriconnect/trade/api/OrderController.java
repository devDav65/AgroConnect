package tg.agriconnect.trade.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tg.agriconnect.common.infrastructure.OpenApiConfig;
import tg.agriconnect.common.pagination.PageQuery;
import tg.agriconnect.common.pagination.PageResponse;
import tg.agriconnect.trade.api.NegotiationDtos.VersionRequest;
import tg.agriconnect.trade.api.OrderDtos.AcceptOfferRequest;
import tg.agriconnect.trade.api.OrderDtos.CancelOrderRequest;
import tg.agriconnect.trade.api.OrderDtos.OrderResponse;
import tg.agriconnect.trade.application.OrderService;
import tg.agriconnect.trade.domain.OrderStatus;

/** Commandes : création par acceptation d'une offre, suivi, paiement déclaré (ADR 0010). */
@RestController
@Tag(name = "Commandes", description = "Commandes issues d'une offre acceptée ; paiement hors plateforme")
@SecurityRequirement(name = OpenApiConfig.BEARER)
class OrderController {

    static final String ORDERS = "/api/v1/orders";

    private final OrderService orders;

    OrderController(OrderService orders) {
        this.orders = orders;
    }

    @PostMapping(NegotiationController.NEGOTIATIONS + "/{id}/accept")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('negotiation:write') and hasAuthority('order:write')")
    @Operation(summary = "Accepter la dernière offre de l'autre partie : commande confirmée, stock réservé")
    OrderResponse accept(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody AcceptOfferRequest body) {
        return OrderResponse.from(orders.accept(userId(jwt), id, body.version(), body.offerId()));
    }

    @GetMapping(ORDERS + "/{id}")
    @PreAuthorize("hasAuthority('order:write')")
    @Operation(summary = "Lire une commande et son historique (parties seulement)")
    OrderResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return OrderResponse.from(orders.view(userId(jwt), id));
    }

    @PostMapping(ORDERS + "/{id}/deliver")
    @PreAuthorize("hasAuthority('order:write')")
    @Operation(summary = "Déclarer la livraison (vendeur)")
    OrderResponse deliver(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody VersionRequest body) {
        return OrderResponse.from(orders.deliver(userId(jwt), id, body.version()));
    }

    @PostMapping(ORDERS + "/{id}/receive")
    @PreAuthorize("hasAuthority('order:write')")
    @Operation(summary = "Confirmer la réception (acheteur)")
    OrderResponse receive(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody VersionRequest body) {
        return OrderResponse.from(orders.receive(userId(jwt), id, body.version()));
    }

    @PostMapping(ORDERS + "/{id}/declare-payment")
    @PreAuthorize("hasAuthority('order:write')")
    @Operation(summary = "Déclarer avoir payé hors plateforme (acheteur)")
    OrderResponse declarePayment(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody VersionRequest body) {
        return OrderResponse.from(orders.declarePayment(userId(jwt), id, body.version()));
    }

    @PostMapping(ORDERS + "/{id}/confirm-payment")
    @PreAuthorize("hasAuthority('order:write')")
    @Operation(summary = "Confirmer la réception du paiement (vendeur)")
    OrderResponse confirmPayment(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody VersionRequest body) {
        return OrderResponse.from(orders.confirmPayment(userId(jwt), id, body.version()));
    }

    @PostMapping(ORDERS + "/{id}/cancel")
    @PreAuthorize("hasAuthority('order:write')")
    @Operation(summary = "Annuler (avant livraison) : la quantité revient sur l'annonce")
    OrderResponse cancel(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody CancelOrderRequest body) {
        return OrderResponse.from(orders.cancel(userId(jwt), id, body.version(), body.reason()));
    }

    @GetMapping("/api/v1/me/orders")
    @PreAuthorize("hasAuthority('order:write')")
    @Operation(summary = "Mes commandes comme acheteur (défaut) ou vendeur (tri : createdAt, updatedAt)")
    PageResponse<OrderResponse> mine(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "BUYER") OrderService.Side side,
            @RequestParam(required = false) OrderStatus status,
            @Valid @ParameterObject PageQuery page) {
        return orders.mine(userId(jwt), side, status, page).map(OrderResponse::from);
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
