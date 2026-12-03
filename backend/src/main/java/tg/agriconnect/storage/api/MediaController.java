package tg.agriconnect.storage.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tg.agriconnect.common.infrastructure.OpenApiConfig;
import tg.agriconnect.storage.api.MediaDtos.MediaResponse;
import tg.agriconnect.storage.api.MediaDtos.StartUploadRequest;
import tg.agriconnect.storage.api.MediaDtos.UploadResponse;
import tg.agriconnect.storage.application.MediaService;
import tg.agriconnect.storage.application.MediaService.Upload;

/** Photos : envoi direct au stockage par URL pré-signée, puis confirmation (ADR 0007). */
@RestController
@RequestMapping("/api/v1/media")
@SecurityRequirement(name = OpenApiConfig.BEARER)
@Tag(name = "Photos", description = "Envoi de photos par URL pré-signée")
class MediaController {

    private final MediaService mediaService;

    MediaController(MediaService mediaService) {
        this.mediaService = mediaService;
    }

    @PostMapping("/uploads")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('media:upload')")
    @Operation(summary = "Obtenir une URL d'envoi (5 min)")
    UploadResponse startUpload(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody StartUploadRequest request) {
        Upload upload = mediaService.startUpload(userId(jwt), request.contentType(), request.sizeBytes());
        return UploadResponse.of(upload.media().getId(), upload.uploadUrl(), upload.media(), upload.expiresAt());
    }

    @PostMapping("/{id}/confirmation")
    @PreAuthorize("hasAuthority('media:upload')")
    @Operation(summary = "Confirmer l'envoi : vérification du type réel et réencodage (EXIF supprimé)")
    MediaResponse confirm(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        UUID owner = userId(jwt);
        mediaService.confirm(owner, id);
        return MediaResponse.from(mediaService.urlsOf(owner, id));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('media:upload')")
    @Operation(summary = "Lire une de mes photos (URL signées renouvelées)")
    MediaResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return MediaResponse.from(mediaService.urlsOf(userId(jwt), id));
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
