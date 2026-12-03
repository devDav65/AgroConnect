package tg.agriconnect.marketplace.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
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
import tg.agriconnect.marketplace.api.PurchaseRequestDtos.CreatePurchaseRequestRequest;
import tg.agriconnect.marketplace.api.PurchaseRequestDtos.PurchaseRequestResponse;
import tg.agriconnect.marketplace.application.PurchaseRequestService;
import tg.agriconnect.marketplace.domain.PurchaseRequestStatus;
import tg.agriconnect.marketplace.infrastructure.OpenNeedsQuery;

/** Demandes d'achat : demandes ciblées vers un vendeur et besoins ouverts (ADR 0009). */
@RestController
@Tag(name = "Demandes d'achat", description = "Demandes ciblées et besoins ouverts des acheteurs")
@SecurityRequirement(name = OpenApiConfig.BEARER)
class PurchaseRequestController {

    static final String REQUESTS = "/api/v1/purchase-requests";
    static final String RESPOND = "purchase-request:respond";

    private final PurchaseRequestService requests;

    PurchaseRequestController(PurchaseRequestService requests) {
        this.requests = requests;
    }

    @PostMapping(REQUESTS)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('purchase-request:create')")
    @Operation(summary = "Envoyer une demande ciblée ou publier un besoin (Idempotency-Key recommandé)")
    @Parameter(name = IdempotencyFilter.HEADER, in = ParameterIn.HEADER, description = "Clé unique par création")
    PurchaseRequestResponse create(Authentication auth, @Valid @RequestBody CreatePurchaseRequestRequest body) {
        return PurchaseRequestResponse.from(
                requests.create(userId(auth), body.id(), body.request().toDraft()));
    }

    @GetMapping(REQUESTS)
    @PreAuthorize("hasAuthority('" + RESPOND + "')")
    @Operation(summary = "Besoins ouverts des acheteurs (producteurs), les plus récents d'abord")
    PageResponse<PurchaseRequestResponse> openNeeds(
            Authentication auth,
            @RequestParam(required = false) @Pattern(regexp = ListingDtos.CODE_REGEX) String categoryCode,
            @RequestParam(required = false) @Pattern(regexp = ListingDtos.CODE_REGEX) String productCode,
            @RequestParam(required = false) @Pattern(regexp = ListingDtos.CODE_REGEX) String regionCode,
            @Valid @ParameterObject PageQuery page) {
        return requests.openNeeds(userId(auth), new OpenNeedsQuery.Filters(categoryCode, productCode, regionCode), page)
                .map(PurchaseRequestResponse::from);
    }

    @GetMapping(REQUESTS + "/{id}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Lire une demande (acheteur, vendeur ciblé, ou producteur pour un besoin ouvert)")
    PurchaseRequestResponse get(Authentication auth, @PathVariable UUID id) {
        return PurchaseRequestResponse.from(requests.view(userId(auth), canRespond(auth), id));
    }

    @PostMapping(REQUESTS + "/{id}/accept")
    @PreAuthorize("hasAuthority('" + RESPOND + "')")
    @Operation(summary = "Accepter une demande reçue (vendeur)")
    PurchaseRequestResponse accept(Authentication auth, @PathVariable UUID id) {
        return PurchaseRequestResponse.from(requests.accept(userId(auth), true, id));
    }

    @PostMapping(REQUESTS + "/{id}/decline")
    @PreAuthorize("hasAuthority('" + RESPOND + "')")
    @Operation(summary = "Refuser une demande reçue (vendeur)")
    PurchaseRequestResponse decline(Authentication auth, @PathVariable UUID id) {
        return PurchaseRequestResponse.from(requests.decline(userId(auth), true, id));
    }

    @PostMapping(REQUESTS + "/{id}/cancel")
    @PreAuthorize("hasAuthority('purchase-request:create')")
    @Operation(summary = "Retirer ma demande (annulée) ou fermer mon besoin (clos)")
    PurchaseRequestResponse cancel(Authentication auth, @PathVariable UUID id) {
        return PurchaseRequestResponse.from(requests.cancel(userId(auth), canRespond(auth), id));
    }

    @GetMapping("/api/v1/me/purchase-requests")
    @PreAuthorize("hasAuthority('purchase-request:create')")
    @Operation(summary = "Mes demandes envoyées et mes besoins (tri : createdAt, updatedAt)")
    PageResponse<PurchaseRequestResponse> sent(
            Authentication auth,
            @RequestParam(required = false) PurchaseRequestStatus status,
            @Valid @ParameterObject PageQuery page) {
        return requests.sent(userId(auth), status, page).map(PurchaseRequestResponse::from);
    }

    @GetMapping("/api/v1/me/purchase-requests/received")
    @PreAuthorize("hasAuthority('" + RESPOND + "')")
    @Operation(summary = "Demandes reçues sur mes annonces (tri : createdAt, updatedAt)")
    PageResponse<PurchaseRequestResponse> received(
            Authentication auth,
            @RequestParam(required = false) PurchaseRequestStatus status,
            @Valid @ParameterObject PageQuery page) {
        return requests.received(userId(auth), status, page).map(PurchaseRequestResponse::from);
    }

    private static UUID userId(Authentication auth) {
        return UUID.fromString(((Jwt) auth.getPrincipal()).getSubject());
    }

    private static boolean canRespond(Authentication auth) {
        return auth.getAuthorities().stream().anyMatch(a -> RESPOND.equals(a.getAuthority()));
    }
}
