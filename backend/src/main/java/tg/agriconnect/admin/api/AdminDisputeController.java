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
import tg.agriconnect.moderation.DisputeView;
import tg.agriconnect.moderation.admin.DisputeManagement;
import tg.agriconnect.moderation.admin.DisputeManagement.DisputeDetail;
import tg.agriconnect.moderation.domain.DisputeStatus;

/** Médiation des litiges par le support (ADR 0012). */
@RestController
@RequestMapping("/api/v1/admin/disputes")
@SecurityRequirement(name = OpenApiConfig.BEARER)
@Tag(name = "Back-office — litiges", description = "File, fiche avec la commande, clôture avec conclusion")
class AdminDisputeController {

    private final DisputeManagement disputes;

    AdminDisputeController(DisputeManagement disputes) {
        this.disputes = disputes;
    }

    @Schema(description = "Conclusion montrée aux deux parties (3 à 1000 caractères)")
    record ConclusionRequest(
            @NotBlank @Size(min = 3, max = 1000) String conclusion) {}

    @GetMapping
    @PreAuthorize("hasAuthority('dispute:manage')")
    @Operation(summary = "Litiges (ouverts : les plus anciens d'abord)")
    PageResponse<DisputeView> list(
            @RequestParam(required = false) DisputeStatus status, @Valid @ParameterObject PageQuery page) {
        return disputes.list(status, page);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('dispute:manage')")
    @Operation(summary = "Fiche d'un litige et de la commande concernée")
    DisputeDetail get(@PathVariable UUID id) {
        return disputes.get(id);
    }

    @PostMapping("/{id}/resolution")
    @PreAuthorize("hasAuthority('dispute:manage')")
    @Operation(summary = "Clore : accord trouvé (RESOLVED) ; parties notifiées")
    DisputeDetail resolve(@PathVariable UUID id, @Valid @RequestBody ConclusionRequest body) {
        return disputes.close(id, DisputeStatus.RESOLVED, body.conclusion(), CurrentAdmin.id());
    }

    @PostMapping("/{id}/rejection")
    @PreAuthorize("hasAuthority('dispute:manage')")
    @Operation(summary = "Clore : litige non fondé (REJECTED) ; parties notifiées")
    DisputeDetail reject(@PathVariable UUID id, @Valid @RequestBody ConclusionRequest body) {
        return disputes.close(id, DisputeStatus.REJECTED, body.conclusion(), CurrentAdmin.id());
    }
}
