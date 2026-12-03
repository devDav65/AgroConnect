package tg.agriconnect.marketplace.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tg.agriconnect.common.idempotency.IdempotencyFilter;
import tg.agriconnect.common.infrastructure.OpenApiConfig;
import tg.agriconnect.common.pagination.PageQuery;
import tg.agriconnect.common.pagination.PageResponse;
import tg.agriconnect.common.security.CurrentActor;
import tg.agriconnect.marketplace.api.ListingDtos.CreateListingRequest;
import tg.agriconnect.marketplace.api.ListingDtos.ListingResponse;
import tg.agriconnect.marketplace.api.ListingDtos.UpdateListingRequest;
import tg.agriconnect.marketplace.application.ListingReadLimits;
import tg.agriconnect.marketplace.application.ListingSearchService;
import tg.agriconnect.marketplace.application.ListingService;
import tg.agriconnect.marketplace.domain.ListingStatus;

/** Annonces de vente : gestion par le vendeur et lecture d'une annonce. */
@RestController
@Tag(name = "Annonces", description = "Annonces de vente des producteurs")
class ListingController {

    static final String LISTINGS = "/api/v1/listings";

    private final ListingService listings;
    private final ListingSearchService search;
    private final ListingReadLimits readLimits;

    ListingController(ListingService listings, ListingSearchService search, ListingReadLimits readLimits) {
        this.listings = listings;
        this.search = search;
        this.readLimits = readLimits;
    }

    @PostMapping(LISTINGS)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('listing:create')")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(summary = "Publier une annonce (Idempotency-Key recommandé)")
    @Parameter(
            name = IdempotencyFilter.HEADER,
            in = ParameterIn.HEADER,
            description = "Clé unique par création (synchronisation hors ligne)")
    ListingResponse create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateListingRequest request) {
        return ListingResponse.from(
                listings.create(userId(jwt), request.id(), request.listing().toDraft()));
    }

    @GetMapping(LISTINGS)
    @Operation(summary = "Rechercher des annonces publiées (tri : publishedAt, priceXof, distance)")
    PageResponse<ListingResponse> search(
            @Valid @ParameterObject ListingSearchParams params,
            @Valid @ParameterObject PageQuery page,
            HttpServletRequest http) {
        var viewer = CurrentActor.id();
        if (viewer.isEmpty()) {
            readLimits.consume(http.getRemoteAddr());
        }
        return search.search(params.toCriteria(), page, viewer.orElse(null)).map(ListingResponse::from);
    }

    @GetMapping(LISTINGS + "/{id}")
    @Operation(summary = "Lire une annonce (publique si publiée ; toutes les miennes si connecté)")
    ListingResponse get(@PathVariable UUID id, HttpServletRequest http) {
        var viewer = CurrentActor.id();
        if (viewer.isEmpty()) {
            readLimits.consume(http.getRemoteAddr());
        }
        return ListingResponse.from(listings.view(viewer, id));
    }

    @PutMapping(LISTINGS + "/{id}")
    @PreAuthorize("hasAuthority('listing:update')")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(summary = "Modifier mon annonce (prolonge aussi une annonce expirée)")
    ListingResponse update(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody UpdateListingRequest request) {
        return ListingResponse.from(listings.update(
                userId(jwt), id, request.version(), request.listing().toDraft()));
    }

    @PostMapping(LISTINGS + "/{id}/pause")
    @PreAuthorize("hasAuthority('listing:update')")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(summary = "Mettre en pause")
    ListingResponse pause(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return ListingResponse.from(listings.pause(userId(jwt), id));
    }

    @PostMapping(LISTINGS + "/{id}/resume")
    @PreAuthorize("hasAuthority('listing:update')")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(summary = "Reprendre (annonce en pause ou expirée puis prolongée)")
    ListingResponse resume(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return ListingResponse.from(listings.resume(userId(jwt), id));
    }

    @PostMapping(LISTINGS + "/{id}/close")
    @PreAuthorize("hasAuthority('listing:update')")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(summary = "Clôturer (définitif)")
    ListingResponse close(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return ListingResponse.from(listings.close(userId(jwt), id));
    }

    @DeleteMapping(LISTINGS + "/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('listing:update')")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(summary = "Supprimer mon annonce")
    void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        listings.delete(userId(jwt), id);
    }

    @GetMapping("/api/v1/me/listings")
    @PreAuthorize("hasAuthority('listing:update')")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(summary = "Mes annonces (tri : createdAt, updatedAt, priceXof)")
    PageResponse<ListingResponse> mine(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) ListingStatus status,
            @Valid @ParameterObject PageQuery page) {
        return listings.mine(userId(jwt), status, page).map(ListingResponse::from);
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
