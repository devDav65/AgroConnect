package tg.agriconnect.identity.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tg.agriconnect.common.infrastructure.OpenApiConfig;
import tg.agriconnect.identity.api.AdminAuthDtos.AdminChallengeRequest;
import tg.agriconnect.identity.api.AdminAuthDtos.AdminLoginRequest;
import tg.agriconnect.identity.api.AdminAuthDtos.AdminLoginStepResponse;
import tg.agriconnect.identity.api.AdminAuthDtos.AdminPasswordRequest;
import tg.agriconnect.identity.api.AdminAuthDtos.AdminRefreshRequest;
import tg.agriconnect.identity.api.AdminAuthDtos.MfaCodeRequest;
import tg.agriconnect.identity.api.AdminAuthDtos.MfaEnrolledResponse;
import tg.agriconnect.identity.api.AdminAuthDtos.MfaEnrollmentResponse;
import tg.agriconnect.identity.api.AuthDtos.TokenResponse;
import tg.agriconnect.identity.application.AdminAuthService;
import tg.agriconnect.identity.application.AuthService;

/** Connexion au back-office : mot de passe puis MFA TOTP obligatoire (ADR 0005). */
@RestController
@RequestMapping(AdminAuthController.BASE_PATH)
@Tag(name = "Back-office — authentification", description = "Connexion admin avec MFA TOTP, jetons et déconnexion")
class AdminAuthController {

    static final String BASE_PATH = "/api/v1/admin/auth";

    private final AdminAuthService adminAuthService;
    private final AuthService authService;

    AdminAuthController(AdminAuthService adminAuthService, AuthService authService) {
        this.adminAuthService = adminAuthService;
        this.authService = authService;
    }

    @PostMapping("/login")
    @Operation(
            summary = "Connexion admin : numéro et mot de passe",
            description = "Renvoie l'étape suivante (CHANGE_PASSWORD, ENROLL_MFA ou VERIFY_MFA) et un défi valable "
                    + "5 min. Aucun jeton de session avant la MFA.")
    AdminLoginStepResponse login(@Valid @RequestBody AdminLoginRequest request, HttpServletRequest http) {
        return AdminLoginStepResponse.from(
                adminAuthService.login(request.phone(), request.password(), AuthController.clientInfo(http)));
    }

    @PostMapping("/password")
    @Operation(summary = "Remplacer le mot de passe temporaire (première connexion)")
    AdminLoginStepResponse replaceTemporaryPassword(
            @Valid @RequestBody AdminPasswordRequest request, HttpServletRequest http) {
        return AdminLoginStepResponse.from(adminAuthService.replaceTemporaryPassword(
                request.challengeToken(), request.newPassword(), AuthController.clientInfo(http)));
    }

    @PostMapping("/mfa/enrollment")
    @Operation(
            summary = "Commencer l'enrôlement MFA",
            description = "Génère un secret TOTP (QR code et saisie manuelle). Un nouvel appel le remplace.")
    MfaEnrollmentResponse startEnrollment(@Valid @RequestBody AdminChallengeRequest request, HttpServletRequest http) {
        var enrollment = adminAuthService.startEnrollment(request.challengeToken(), AuthController.clientInfo(http));
        return new MfaEnrollmentResponse(enrollment.otpauthUri(), enrollment.secret());
    }

    @PostMapping("/mfa/enrollment/confirm")
    @Operation(
            summary = "Confirmer l'enrôlement MFA avec un premier code",
            description = "Ouvre la session et renvoie 10 codes de secours, affichés une seule fois.")
    MfaEnrolledResponse confirmEnrollment(@Valid @RequestBody MfaCodeRequest request, HttpServletRequest http) {
        var enrolled = adminAuthService.confirmEnrollment(
                request.challengeToken(), request.code(), AuthController.clientInfo(http));
        return new MfaEnrolledResponse(TokenResponse.from(enrolled.tokens()), enrolled.backupCodes());
    }

    @PostMapping("/mfa/verify")
    @Operation(
            summary = "Vérifier la MFA",
            description = "Code à 6 chiffres de l'application d'authentification, ou code de secours (usage unique).")
    TokenResponse verifyMfa(@Valid @RequestBody MfaCodeRequest request, HttpServletRequest http) {
        return TokenResponse.from(
                adminAuthService.verifyMfa(request.challengeToken(), request.code(), AuthController.clientInfo(http)));
    }

    @PostMapping("/refresh")
    @Operation(
            summary = "Renouveler les jetons admin",
            description = "Rotation à chaque usage ; session de 8 h au plus et 30 min d'inactivité au plus.")
    TokenResponse refresh(@Valid @RequestBody AdminRefreshRequest request, HttpServletRequest http) {
        return TokenResponse.from(adminAuthService.refresh(request.refreshToken(), AuthController.clientInfo(http)));
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("isAuthenticated()")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(summary = "Se déconnecter du back-office", description = "Révoque la session admin courante.")
    void logout(@AuthenticationPrincipal Jwt jwt) {
        CurrentSession current = CurrentSession.of(jwt);
        authService.logout(current.userId(), current.sessionId());
    }
}
