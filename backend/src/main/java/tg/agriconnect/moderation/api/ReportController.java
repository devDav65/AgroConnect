package tg.agriconnect.moderation.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tg.agriconnect.common.infrastructure.OpenApiConfig;
import tg.agriconnect.moderation.application.ReportService;
import tg.agriconnect.moderation.application.ReportService.ReportReceipt;
import tg.agriconnect.moderation.domain.Report;
import tg.agriconnect.moderation.domain.ReportReason;
import tg.agriconnect.moderation.domain.ReportTargetType;

/** Signalement d'un contenu ou d'un compte par un utilisateur (ADR 0012). */
@RestController
@Tag(name = "Signalements", description = "Signaler une annonce, un besoin, un message ou un compte")
@SecurityRequirement(name = OpenApiConfig.BEARER)
class ReportController {

    static final String RESPOND = "purchase-request:respond";

    private final ReportService reports;

    ReportController(ReportService reports) {
        this.reports = reports;
    }

    @Schema(
            description = "targetType : LISTING (annonce), PURCHASE_REQUEST (besoin ouvert), MESSAGE ou USER ;"
                    + " comment facultatif (500 caractères au plus)")
    record ReportRequest(
            @NotNull ReportTargetType targetType,
            @NotNull UUID targetId,
            @NotNull ReportReason reason,
            @Size(max = Report.COMMENT_MAX_LENGTH) String comment) {}

    @Schema(
            description =
                    "Signalement enregistré : l'équipe le traite ; l'auteur reste anonyme pour la personne signalée.")
    record ReportResponse(UUID id, ReportTargetType targetType, UUID targetId, Instant createdAt) {

        static ReportResponse from(ReportReceipt receipt) {
            return new ReportResponse(receipt.id(), receipt.targetType(), receipt.targetId(), receipt.createdAt());
        }
    }

    @PostMapping("/api/v1/reports")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('report:create')")
    @Operation(
            summary = "Signaler un contenu ou un compte",
            description = "Seulement un contenu visible de l'appelant (sinon 404 du contenu), pas le sien"
                    + " (REPORT_TARGET_INVALID), un seul signalement ouvert par contenu (REPORT_ALREADY_EXISTS),"
                    + " 10 par heure.")
    ReportResponse create(Authentication auth, @Valid @RequestBody ReportRequest body) {
        UUID reporter = UUID.fromString(((Jwt) auth.getPrincipal()).getSubject());
        boolean canRespond = auth.getAuthorities().stream().anyMatch(a -> RESPOND.equals(a.getAuthority()));
        return ReportResponse.from(reports.create(
                reporter, canRespond, body.targetType(), body.targetId(), body.reason(), body.comment()));
    }
}
