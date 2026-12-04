package tg.agriconnect.moderation.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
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
import tg.agriconnect.common.pagination.PageResponse;
import tg.agriconnect.moderation.DisputeView;
import tg.agriconnect.moderation.application.DisputeService;
import tg.agriconnect.moderation.domain.Dispute;

/** Litiges sur une commande, médiés par le support (ADR 0012). */
@RestController
@Tag(name = "Litiges", description = "Ouvrir et suivre un litige sur une commande")
@SecurityRequirement(name = OpenApiConfig.BEARER)
class DisputeController {

    private final DisputeService disputes;

    DisputeController(DisputeService disputes) {
        this.disputes = disputes;
    }

    @Schema(description = "Ce qui s'est passé (10 à 1000 caractères), lu par le support et par l'autre partie")
    record DisputeRequest(
            @NotBlank @Size(min = 10, max = Dispute.TEXT_MAX_LENGTH)
            String description) {}

    @PostMapping("/api/v1/orders/{orderId}/disputes")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('dispute:write')")
    @Operation(
            summary = "Ouvrir un litige",
            description = "Commande non annulée, jusqu'à 30 jours après sa fin, un seul litige ouvert à la fois."
                    + " Médiation seulement : AgriConnect ne détient pas de fonds.")
    DisputeView open(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId, @Valid @RequestBody DisputeRequest body) {
        return disputes.open(UUID.fromString(jwt.getSubject()), orderId, body.description());
    }

    @GetMapping("/api/v1/me/disputes")
    @PreAuthorize("hasAuthority('dispute:write')")
    @Operation(summary = "Mes litiges (ouverts par moi ou contre moi), les plus récents d'abord")
    PageResponse<DisputeView> mine(@AuthenticationPrincipal Jwt jwt, @Valid @ParameterObject PageQuery page) {
        return disputes.mine(UUID.fromString(jwt.getSubject()), page);
    }

    @GetMapping("/api/v1/disputes/{id}")
    @PreAuthorize("hasAuthority('dispute:write')")
    @Operation(summary = "Un litige dont je suis partie")
    DisputeView get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return disputes.get(UUID.fromString(jwt.getSubject()), id);
    }
}
