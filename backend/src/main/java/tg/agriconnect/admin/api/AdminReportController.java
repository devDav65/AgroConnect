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
import tg.agriconnect.admin.api.AdminDtos.ReasonRequest;
import tg.agriconnect.common.infrastructure.OpenApiConfig;
import tg.agriconnect.common.pagination.PageQuery;
import tg.agriconnect.common.pagination.PageResponse;
import tg.agriconnect.moderation.admin.ReportReview;
import tg.agriconnect.moderation.admin.ReportReview.ReportDetail;
import tg.agriconnect.moderation.admin.ReportReview.ReportSummary;
import tg.agriconnect.moderation.domain.ReportStatus;
import tg.agriconnect.moderation.domain.ReportTargetType;

/** Traitement des signalements (ADR 0012). */
@RestController
@RequestMapping("/api/v1/admin/reports")
@SecurityRequirement(name = OpenApiConfig.BEARER)
@Tag(name = "Back-office — signalements", description = "File, contexte, classement et mesures")
class AdminReportController {

    private final ReportReview review;

    AdminReportController(ReportReview review) {
        this.review = review;
    }

    @Schema(description = "Note interne facultative du classement sans suite")
    record DismissRequest(@Size(max = 500) String note) {}

    @Schema(description = "Motif de la mesure, montré au vendeur pour un retrait d'annonce (300 caractères au plus)")
    record ModerationReasonRequest(
            @NotBlank @Size(min = 3, max = 300) String reason) {}

    @GetMapping
    @PreAuthorize("hasAuthority('report:review')")
    @Operation(summary = "Signalements (ouverts : les plus anciens d'abord)")
    PageResponse<ReportSummary> list(
            @RequestParam(required = false) ReportStatus status,
            @RequestParam(required = false) ReportTargetType targetType,
            @Valid @ParameterObject PageQuery page) {
        return review.list(status, targetType, page);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('report:review')")
    @Operation(
            summary = "Fiche d'un signalement",
            description = "Pour un message : le message et ses 5 précédents ; consultation journalisée.")
    ReportDetail get(@PathVariable UUID id) {
        return review.get(id, CurrentAdmin.id());
    }

    @PostMapping("/{id}/dismissal")
    @PreAuthorize("hasAuthority('report:review')")
    @Operation(summary = "Classer sans suite")
    ReportDetail dismiss(@PathVariable UUID id, @Valid @RequestBody DismissRequest body) {
        return review.dismiss(id, CurrentAdmin.id(), body.note());
    }

    @PostMapping("/{id}/listing-removal")
    @PreAuthorize("hasAuthority('report:review')")
    @Operation(summary = "Retirer l'annonce signalée (définitif ; vendeur notifié avec le motif)")
    ReportDetail removeListing(@PathVariable UUID id, @Valid @RequestBody ModerationReasonRequest body) {
        return review.removeListing(id, CurrentAdmin.id(), body.reason());
    }

    @PostMapping("/{id}/message-hiding")
    @PreAuthorize("hasAuthority('report:review')")
    @Operation(summary = "Masquer le message signalé")
    ReportDetail hideMessage(@PathVariable UUID id, @Valid @RequestBody ModerationReasonRequest body) {
        return review.hideMessage(id, CurrentAdmin.id(), body.reason());
    }

    @PostMapping("/{id}/user-suspension")
    @PreAuthorize("hasAuthority('report:review') and hasAuthority('user:suspend')")
    @Operation(summary = "Suspendre le compte signalé (sessions révoquées)")
    ReportDetail suspendUser(@PathVariable UUID id, @Valid @RequestBody ReasonRequest body) {
        return review.suspendUser(id, CurrentAdmin.id(), body.reason());
    }
}
