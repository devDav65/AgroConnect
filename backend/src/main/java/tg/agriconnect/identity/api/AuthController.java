package tg.agriconnect.identity.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.net.InetAddress;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tg.agriconnect.common.infrastructure.OpenApiConfig;
import tg.agriconnect.identity.api.AuthDtos.LoginRequest;
import tg.agriconnect.identity.api.AuthDtos.OtpRequest;
import tg.agriconnect.identity.api.AuthDtos.PasswordResetRequest;
import tg.agriconnect.identity.api.AuthDtos.RefreshRequest;
import tg.agriconnect.identity.api.AuthDtos.RegisterRequest;
import tg.agriconnect.identity.api.AuthDtos.TokenResponse;
import tg.agriconnect.identity.application.AuthService;
import tg.agriconnect.identity.application.ClientInfo;
import tg.agriconnect.identity.application.OtpService;
import tg.agriconnect.identity.application.RegisterCommand;

@RestController
@RequestMapping(AuthController.BASE_PATH)
@Tag(name = "Authentification", description = "Inscription, OTP, connexion, jetons et déconnexion")
class AuthController {

    static final String BASE_PATH = "/api/v1/auth";

    private final AuthService authService;
    private final OtpService otpService;

    AuthController(AuthService authService, OtpService otpService) {
        this.authService = authService;
        this.otpService = otpService;
    }

    @PostMapping("/otp")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(
            summary = "Demander un code OTP par SMS",
            description = "Réponse identique que le numéro ait un compte ou non. Nouveau code après 60 s.")
    void requestOtp(@Valid @RequestBody OtpRequest request, HttpServletRequest http) {
        otpService.request(request.phone(), request.purpose(), http.getRemoteAddr());
    }

    @PostMapping("/register")
    @Operation(summary = "S'inscrire avec le code OTP reçu", description = "Renvoie les jetons de la nouvelle session.")
    ResponseEntity<TokenResponse> register(@Valid @RequestBody RegisterRequest request, HttpServletRequest http) {
        var tokens = authService.register(
                new RegisterCommand(
                        request.phone(),
                        request.otp(),
                        request.password(),
                        request.displayName(),
                        request.roles(),
                        request.deviceId(),
                        request.deviceName()),
                clientInfo(http));
        return ResponseEntity.created(URI.create("/api/v1/me")).body(TokenResponse.from(tokens));
    }

    @PostMapping("/login")
    @Operation(summary = "Se connecter par numéro et mot de passe")
    TokenResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        return TokenResponse.from(authService.login(
                request.phone(), request.password(), request.deviceId(), request.deviceName(), clientInfo(http)));
    }

    @PostMapping("/refresh")
    @Operation(
            summary = "Renouveler les jetons",
            description = "Le refresh token présenté est consommé. Le réutiliser révoque toute la session, sauf "
                    + "rejeu par le même appareil (deviceId) dans les 60 s, tant que son successeur n'a pas "
                    + "servi : le successeur est alors révoqué et une nouvelle paire est émise (ADR 0004).")
    TokenResponse refresh(@Valid @RequestBody RefreshRequest request, HttpServletRequest http) {
        return TokenResponse.from(authService.refresh(request.refreshToken(), request.deviceId(), clientInfo(http)));
    }

    @PostMapping("/password-reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(
            summary = "Réinitialiser le mot de passe avec un code OTP",
            description = "Demander d'abord un code (purpose PASSWORD_RESET). Toutes les sessions sont révoquées.")
    void resetPassword(@Valid @RequestBody PasswordResetRequest request, HttpServletRequest http) {
        authService.resetPassword(request.phone(), request.otp(), request.newPassword(), clientInfo(http));
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("isAuthenticated()")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(
            summary = "Se déconnecter",
            description = "Révoque la session courante. L'access token reste valable 15 min au plus.")
    void logout(@AuthenticationPrincipal Jwt jwt) {
        CurrentSession current = CurrentSession.of(jwt);
        authService.logout(current.userId(), current.sessionId());
    }

    private static ClientInfo clientInfo(HttpServletRequest http) {
        InetAddress ip;
        try {
            ip = InetAddress.ofLiteral(http.getRemoteAddr()); // littéral IP uniquement, jamais de résolution DNS
        } catch (IllegalArgumentException | NullPointerException notAnIp) {
            ip = null;
        }
        return new ClientInfo(ip, http.getHeader("User-Agent"));
    }
}
