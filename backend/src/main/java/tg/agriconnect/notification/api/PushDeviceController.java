package tg.agriconnect.notification.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tg.agriconnect.common.infrastructure.OpenApiConfig;
import tg.agriconnect.common.security.CurrentActor;
import tg.agriconnect.notification.PushPlatform;
import tg.agriconnect.notification.application.PushDeviceService;

/**
 * Appareil de la session courante qui reçoit les push (ADR 0013). La session est lue dans l'access
 * token : on ne peut enregistrer ou retirer que son propre appareil.
 */
@RestController
@RequestMapping("/api/v1/me/push-devices/current")
@Tag(name = "Notifications", description = "Notifications in-app : demandes, offres, commandes, messages")
@SecurityRequirement(name = OpenApiConfig.BEARER)
@PreAuthorize("hasAuthority('profile:read')")
class PushDeviceController {

    private final PushDeviceService devices;

    PushDeviceController(PushDeviceService devices) {
        this.devices = devices;
    }

    @Schema(description = "Jeton de l'appareil (FCM), jamais renvoyé par l'API")
    record PushDeviceRequest(
            @NotNull PushPlatform platform,

            @NotBlank @Size(max = 512) @Pattern(regexp = "^[A-Za-z0-9_:\\-.]+$")
            String token) {}

    @PutMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(
            summary = "Enregistrer l'appareil de cette session pour les push",
            description = "À appeler après la connexion et à chaque démarrage de l'application.")
    void register(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PushDeviceRequest request) {
        devices.register(userId(jwt), sessionId(jwt), request.platform(), request.token());
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Ne plus recevoir de push sur l'appareil de cette session")
    void unregister(@AuthenticationPrincipal Jwt jwt) {
        devices.unregister(userId(jwt), sessionId(jwt));
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }

    private static UUID sessionId(Jwt jwt) {
        return UUID.fromString(jwt.getClaimAsString(CurrentActor.SESSION_CLAIM));
    }
}
