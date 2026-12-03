package tg.agriconnect.identity.api;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import tg.agriconnect.identity.api.AuthDtos.TokenResponse;
import tg.agriconnect.identity.application.AdminAuthService.AdminLoginResult;
import tg.agriconnect.identity.application.AdminLoginStep;
import tg.agriconnect.identity.application.PasswordPolicy;
import tg.agriconnect.identity.domain.User;

/** DTO de la connexion au back-office {@code /api/v1/admin/auth} (ADR 0005). */
final class AdminAuthDtos {

    private AdminAuthDtos() {}

    @Schema(description = "Connexion admin : numéro et mot de passe")
    record AdminLoginRequest(
            @Schema(example = "+22890123456") @NotBlank @Pattern(regexp = User.TOGO_PHONE_E164_REGEX)
            String phone,

            @NotNull @Size(max = PasswordPolicy.MAX_LENGTH) String password) {

        @Override
        public String toString() {
            return "AdminLoginRequest[]";
        }
    }

    @Schema(description = "Étape suivante de la connexion admin et défi à présenter")
    record AdminLoginStepResponse(AdminLoginStep nextStep, String challengeToken, Instant challengeExpiresAt) {

        static AdminLoginStepResponse from(AdminLoginResult result) {
            return new AdminLoginStepResponse(result.nextStep(), result.challengeToken(), result.challengeExpiresAt());
        }

        @Override
        public String toString() {
            return "AdminLoginStepResponse[nextStep=" + nextStep + "]";
        }
    }

    @Schema(description = "Remplacement du mot de passe temporaire")
    record AdminPasswordRequest(
            @NotBlank @Size(max = 128) String challengeToken,

            @Schema(description = "8 à 128 caractères, pas un mot de passe courant", minLength = 8, maxLength = 128)
            @NotNull
            @Size(max = PasswordPolicy.MAX_LENGTH)
            String newPassword) {

        @Override
        public String toString() {
            return "AdminPasswordRequest[]";
        }
    }

    @Schema(description = "Défi de connexion admin")
    record AdminChallengeRequest(@NotBlank @Size(max = 128) String challengeToken) {

        @Override
        public String toString() {
            return "AdminChallengeRequest[]";
        }
    }

    @Schema(description = "Secret TOTP à enregistrer dans l'application d'authentification")
    record MfaEnrollmentResponse(
            @Schema(description = "URI otpauth:// à afficher en QR code")
            String otpauthUri,

            @Schema(description = "Secret en Base32, pour une saisie manuelle")
            String secret) {

        @Override
        public String toString() {
            return "MfaEnrollmentResponse[]";
        }
    }

    @Schema(description = "Code de l'application d'authentification (6 chiffres) ou code de secours")
    record MfaCodeRequest(
            @NotBlank @Size(max = 128) String challengeToken,

            @Schema(example = "123456") @NotBlank @Size(max = 16) @Pattern(regexp = "^[0-9A-Za-z\\s-]{6,16}$")
            String code) {

        @Override
        public String toString() {
            return "MfaCodeRequest[]";
        }
    }

    @Schema(description = "Session admin ouverte après l'enrôlement, avec les codes de secours (affichés une fois)")
    record MfaEnrolledResponse(TokenResponse tokens, List<String> backupCodes) {

        @Override
        public String toString() {
            return "MfaEnrolledResponse[]";
        }
    }

    @Schema(description = "Rotation du refresh token d'une session admin")
    record AdminRefreshRequest(@NotBlank @Size(max = 128) String refreshToken) {

        @Override
        public String toString() {
            return "AdminRefreshRequest[]";
        }
    }
}
