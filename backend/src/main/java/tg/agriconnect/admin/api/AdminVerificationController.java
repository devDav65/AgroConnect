package tg.agriconnect.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tg.agriconnect.common.infrastructure.OpenApiConfig;
import tg.agriconnect.common.pagination.PageQuery;
import tg.agriconnect.common.pagination.PageResponse;
import tg.agriconnect.moderation.admin.VerificationReview;
import tg.agriconnect.moderation.admin.VerificationReview.VerificationDetail;
import tg.agriconnect.moderation.admin.VerificationReview.VerificationSummary;

/** Revue des vérifications d'identité (ADR 0012). */
@RestController
@RequestMapping("/api/v1/admin/verifications")
@SecurityRequirement(name = OpenApiConfig.BEARER)
@Tag(name = "Back-office — vérifications", description = "Pièces d'identité : file, consultation, décision")
class AdminVerificationController {

    private final VerificationReview review;

    AdminVerificationController(VerificationReview review) {
        this.review = review;
    }

    @Schema(description = "Motif du refus, montré à l'utilisateur")
    record RejectRequest(@NotBlank @Size(min = 3, max = 300) String reason) {}

    @GetMapping
    @PreAuthorize("hasAuthority('verification:review')")
    @Operation(summary = "Demandes de vérification (en attente : les plus anciennes d'abord)")
    PageResponse<VerificationSummary> list(
            @RequestParam(required = false) VerificationReview.Status status, @Valid @ParameterObject PageQuery page) {
        return review.list(status, page);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('verification:review')")
    @Operation(summary = "Fiche et URL des pièces (5 minutes) ; consultation journalisée")
    VerificationDetail get(@PathVariable UUID id) {
        return review.get(id, CurrentAdmin.id());
    }

    @PostMapping("/{id}/approval")
    @PreAuthorize("hasAuthority('verification:review')")
    @Operation(summary = "Valider : compte VERIFIED, utilisateur notifié")
    VerificationDetail approve(@PathVariable UUID id) {
        return review.approve(id, CurrentAdmin.id());
    }

    @PostMapping("/{id}/rejection")
    @PreAuthorize("hasAuthority('verification:review')")
    @Operation(summary = "Refuser avec un motif : compte REJECTED, utilisateur notifié")
    VerificationDetail reject(@PathVariable UUID id, @Valid @RequestBody RejectRequest body) {
        return review.reject(id, CurrentAdmin.id(), body.reason());
    }
}
