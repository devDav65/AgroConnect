package tg.agriconnect.moderation.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tg.agriconnect.common.infrastructure.OpenApiConfig;
import tg.agriconnect.common.pagination.PageQuery;
import tg.agriconnect.moderation.application.RatingService;
import tg.agriconnect.moderation.application.RatingService.OrderRatings;
import tg.agriconnect.moderation.application.RatingService.RatingSummary;
import tg.agriconnect.moderation.domain.Rating;

/** Évaluations à l'aveugle après une commande terminée (ADR 0012). */
@RestController
@Tag(name = "Évaluations", description = "Évaluer l'autre partie d'une commande terminée ; évaluations publiées")
class RatingController {

    static final String USER_RATINGS = "/api/v1/users/{userId}/ratings";

    private final RatingService ratings;

    RatingController(RatingService ratings) {
        this.ratings = ratings;
    }

    @Schema(description = "1 à 5 étoiles ; commentaire facultatif (300 caractères au plus). Non modifiable.")
    record RatingRequest(
            @NotNull @Min(1) @Max(5) Integer stars,
            @Size(max = Rating.COMMENT_MAX_LENGTH) String comment) {}

    @PostMapping("/api/v1/orders/{orderId}/rating")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('rating:write')")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(
            summary = "Évaluer l'autre partie",
            description = "Commande terminée, dans les 14 jours, une seule fois. L'évaluation reste cachée jusqu'à"
                    + " ce que l'autre partie évalue aussi, ou jusqu'à la fin du délai.")
    OrderRatings rate(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId, @Valid @RequestBody RatingRequest body) {
        return ratings.rate(UUID.fromString(jwt.getSubject()), orderId, body.stars(), body.comment());
    }

    @GetMapping("/api/v1/orders/{orderId}/ratings")
    @PreAuthorize("hasAuthority('rating:write')")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(summary = "Évaluations d'une commande : la mienne, et celle de l'autre partie une fois publiée")
    OrderRatings forOrder(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId) {
        return ratings.forOrder(UUID.fromString(jwt.getSubject()), orderId);
    }

    @GetMapping(USER_RATINGS)
    @Operation(summary = "Évaluations publiées reçues par un utilisateur (sans compte)")
    RatingSummary received(@PathVariable UUID userId, @Valid @ParameterObject PageQuery page) {
        return ratings.received(userId, page);
    }
}
