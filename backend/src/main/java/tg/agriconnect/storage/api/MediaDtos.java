package tg.agriconnect.storage.api;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.net.URI;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import tg.agriconnect.storage.MediaUrls;
import tg.agriconnect.storage.domain.Media;
import tg.agriconnect.storage.domain.MediaStatus;

final class MediaDtos {

    private MediaDtos() {}

    record StartUploadRequest(
            @Schema(
                    description = "Type MIME du fichier",
                    allowableValues = {"image/jpeg", "image/png"})
            @NotBlank
            String contentType,

            @Schema(description = "Taille exacte en octets (8 Mo au plus)", example = "245760") @NotNull @Positive
            Long sizeBytes) {}

    @Schema(description = "Envoyer le fichier par un PUT sur uploadUrl avec ces en-têtes, puis confirmer.")
    record UploadResponse(UUID mediaId, URI uploadUrl, String method, Map<String, String> headers, Instant expiresAt) {

        static UploadResponse of(UUID mediaId, URI url, Media media, Instant expiresAt) {
            return new UploadResponse(
                    mediaId,
                    url,
                    "PUT",
                    Map.of(
                            "Content-Type", media.getDeclaredContentType(),
                            "Content-Length", Long.toString(media.getDeclaredSizeBytes())),
                    expiresAt);
        }
    }

    @Schema(description = "Photo prête : URL de lecture signées, valables jusqu'à expiresAt.")
    record MediaResponse(
            UUID id, MediaStatus status, int width, int height, URI displayUrl, URI thumbnailUrl, Instant expiresAt) {

        static MediaResponse from(MediaUrls urls) {
            return new MediaResponse(
                    urls.id(),
                    MediaStatus.READY,
                    urls.width(),
                    urls.height(),
                    urls.displayUrl(),
                    urls.thumbnailUrl(),
                    urls.expiresAt());
        }
    }
}
