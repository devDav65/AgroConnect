package tg.agriconnect.trade.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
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
import tg.agriconnect.common.idempotency.IdempotencyFilter;
import tg.agriconnect.common.infrastructure.OpenApiConfig;
import tg.agriconnect.common.pagination.PageQuery;
import tg.agriconnect.common.pagination.PageResponse;
import tg.agriconnect.trade.api.NegotiationDtos.CounterOfferRequest;
import tg.agriconnect.trade.api.NegotiationDtos.NegotiationResponse;
import tg.agriconnect.trade.api.NegotiationDtos.OpenNegotiationRequest;
import tg.agriconnect.trade.api.NegotiationDtos.VersionRequest;
import tg.agriconnect.trade.application.NegotiationService;
import tg.agriconnect.trade.domain.NegotiationStatus;

/** Négociations : offres alternées entre l'acheteur et le vendeur (ADR 0010). */
@RestController
@Tag(name = "Négociations", description = "Offres et contre-offres sur une demande d'achat")
@SecurityRequirement(name = OpenApiConfig.BEARER)
class NegotiationController {

    static final String NEGOTIATIONS = "/api/v1/negotiations";
    static final String OFFERS = NEGOTIATIONS + "/{id}/offers";

    private final NegotiationService negotiations;

    NegotiationController(NegotiationService negotiations) {
        this.negotiations = negotiations;
    }

    @PostMapping(NEGOTIATIONS)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('negotiation:write')")
    @Operation(summary = "Ouvrir une négociation avec une première offre (Idempotency-Key recommandé)")
    @Parameter(name = IdempotencyFilter.HEADER, in = ParameterIn.HEADER, description = "Clé unique par offre")
    NegotiationResponse open(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody OpenNegotiationRequest body) {
        return NegotiationResponse.from(negotiations.open(
                userId(jwt),
                body.id(),
                body.purchaseRequestId(),
                body.listingId(),
                body.offer().toTerms()));
    }

    @GetMapping(NEGOTIATIONS + "/{id}")
    @PreAuthorize("hasAuthority('negotiation:write')")
    @Operation(summary = "Lire une négociation et toutes ses offres (parties seulement)")
    NegotiationResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return NegotiationResponse.from(negotiations.view(userId(jwt), id));
    }

    @PostMapping(OFFERS)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('negotiation:write')")
    @Operation(summary = "Faire une contre-offre (Idempotency-Key recommandé)")
    @Parameter(name = IdempotencyFilter.HEADER, in = ParameterIn.HEADER, description = "Clé unique par offre")
    NegotiationResponse counter(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody CounterOfferRequest body) {
        return NegotiationResponse.from(negotiations.counter(
                userId(jwt), id, body.version(), body.offer().toTerms()));
    }

    @PostMapping(NEGOTIATIONS + "/{id}/break")
    @PreAuthorize("hasAuthority('negotiation:write')")
    @Operation(summary = "Rompre la négociation")
    NegotiationResponse breakOff(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody VersionRequest body) {
        return NegotiationResponse.from(negotiations.breakOff(userId(jwt), id, body.version()));
    }

    @GetMapping("/api/v1/me/negotiations")
    @PreAuthorize("hasAuthority('negotiation:write')")
    @Operation(summary = "Mes négociations (tri : updatedAt, createdAt ; dernière offre seulement)")
    PageResponse<NegotiationResponse> mine(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) NegotiationStatus status,
            @RequestParam(required = false) UUID purchaseRequestId,
            @Valid @ParameterObject PageQuery page) {
        return negotiations.mine(userId(jwt), status, purchaseRequestId, page).map(NegotiationResponse::from);
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
