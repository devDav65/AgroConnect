package tg.agriconnect.moderation.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.net.URI;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tg.agriconnect.common.infrastructure.OpenApiConfig;
import tg.agriconnect.identity.domain.VerificationStatus;
import tg.agriconnect.moderation.application.VerificationService;
import tg.agriconnect.moderation.application.VerificationService.MyVerification;
import tg.agriconnect.moderation.domain.IdentityVerification;
import tg.agriconnect.storage.PrivateDocuments;

/** Vérification d'identité de l'utilisateur connecté (ADR 0012). */
@RestController
@RequestMapping("/api/v1/me/verification")
@Tag(name = "Vérification d'identité", description = "Dépôt d'une pièce d'identité, suivi de la décision")
@SecurityRequirement(name = OpenApiConfig.BEARER)
class VerificationController {

    private final VerificationService verifications;
    private final PrivateDocuments documents;

    VerificationController(VerificationService verifications, PrivateDocuments documents) {
        this.verifications = verifications;
        this.documents = documents;
    }

    record DocumentUploadRequest(
            @Schema(allowableValues = {"image/jpeg", "image/png"}) @NotBlank
            String contentType,

            @Schema(description = "Taille exacte en octets (8 Mo au plus)") @NotNull @Positive
            Long sizeBytes) {}

    @Schema(description = "Envoyer la photo par un PUT sur uploadUrl avec ces en-têtes, puis la joindre à la demande.")
    record DocumentUploadResponse(
            UUID documentId, URI uploadUrl, String method, Map<String, String> headers, Instant expiresAt) {}

    @Schema(
            description = "Demande : recto obligatoire, verso facultatif. consent doit valoir true (version du texte :"
                    + " consentVersion de GET /me/verification).")
    record SubmitRequest(@NotNull UUID frontDocumentId, UUID backDocumentId, boolean consent) {}

    @Schema(
            description = "accountStatus : statut du compte ; request* : dernière demande (absente si aucune) ;"
                    + " rejectionReason si refusée.")
    record VerificationResponse(
            VerificationStatus accountStatus,
            String consentVersion,
            UUID requestId,
            IdentityVerification.Status requestStatus,
            String rejectionReason,
            Instant submittedAt,
            Instant decidedAt) {

        static VerificationResponse from(MyVerification v) {
            return new VerificationResponse(
                    v.accountStatus(),
                    VerificationService.CONSENT_VERSION,
                    v.requestId(),
                    v.requestStatus(),
                    v.rejectionReason(),
                    v.submittedAt(),
                    v.decidedAt());
        }
    }

    @GetMapping
    @PreAuthorize("hasAuthority('verification:request')")
    @Operation(summary = "Ma vérification : statut du compte et dernière demande")
    VerificationResponse mine(@AuthenticationPrincipal Jwt jwt) {
        return VerificationResponse.from(verifications.mine(userId(jwt)));
    }

    @PostMapping("/documents")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('verification:request')")
    @Operation(summary = "URL d'envoi d'une photo de pièce d'identité (5 min, bucket privé ; 10 par jour)")
    DocumentUploadResponse upload(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody DocumentUploadRequest body) {
        PrivateDocuments.Upload upload = documents.startUpload(userId(jwt), body.contentType(), body.sizeBytes());
        return new DocumentUploadResponse(
                upload.documentId(), upload.uploadUrl(), "PUT", upload.headers(), upload.expiresAt());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('verification:request')")
    @Operation(summary = "Déposer la demande (photos réencodées sans métadonnées ; 3 par jour)")
    VerificationResponse submit(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody SubmitRequest body) {
        return VerificationResponse.from(
                verifications.submit(userId(jwt), body.frontDocumentId(), body.backDocumentId(), body.consent()));
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
