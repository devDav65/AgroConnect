package tg.agriconnect.identity.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tg.agriconnect.common.infrastructure.OpenApiConfig;
import tg.agriconnect.identity.api.MeDtos.ChangePasswordRequest;
import tg.agriconnect.identity.api.MeDtos.MeResponse;
import tg.agriconnect.identity.api.MeDtos.SessionResponse;
import tg.agriconnect.identity.api.MeDtos.UpdateProfileRequest;
import tg.agriconnect.identity.application.AccountService;

/**
 * Compte de l'utilisateur connecté. L'utilisateur vient toujours du jeton : il n'y a pas
 * d'identifiant d'utilisateur dans l'URL, donc pas d'accès possible au compte d'un autre.
 */
@RestController
@RequestMapping("/api/v1/me")
@SecurityRequirement(name = OpenApiConfig.BEARER)
@Tag(name = "Mon compte", description = "Profil, mot de passe et sessions de l'utilisateur connecté")
class MeController {

    private final AccountService accountService;

    MeController(AccountService accountService) {
        this.accountService = accountService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('profile:read')")
    @Operation(summary = "Lire mon profil")
    MeResponse me(@AuthenticationPrincipal Jwt jwt) {
        return MeResponse.from(accountService.profile(CurrentSession.of(jwt).userId()));
    }

    @PatchMapping
    @PreAuthorize("hasAuthority('profile:update')")
    @Operation(summary = "Modifier mon profil")
    MeResponse updateMe(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody UpdateProfileRequest request) {
        return MeResponse.from(
                accountService.updateProfile(CurrentSession.of(jwt).userId(), request.displayName()));
    }

    @PutMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('profile:update')")
    @Operation(summary = "Changer mon mot de passe", description = "Mes autres sessions sont révoquées.")
    void changePassword(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ChangePasswordRequest request) {
        CurrentSession current = CurrentSession.of(jwt);
        accountService.changePassword(
                current.userId(), current.sessionId(), request.currentPassword(), request.newPassword());
    }

    @GetMapping("/sessions")
    @PreAuthorize("hasAuthority('session:read')")
    @Operation(summary = "Lister mes sessions actives (appareils)")
    List<SessionResponse> sessions(@AuthenticationPrincipal Jwt jwt) {
        CurrentSession current = CurrentSession.of(jwt);
        return SessionResponse.from(accountService.activeSessions(current.userId()), current.sessionId());
    }

    @DeleteMapping("/sessions/{sessionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('session:revoke')")
    @Operation(
            summary = "Révoquer une de mes sessions",
            description = "Ex. téléphone perdu. L'access token de cette session reste valable 15 min au plus.")
    void revokeSession(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID sessionId) {
        accountService.revokeSession(CurrentSession.of(jwt).userId(), sessionId);
    }
}
