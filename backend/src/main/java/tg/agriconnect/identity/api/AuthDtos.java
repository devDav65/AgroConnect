package tg.agriconnect.identity.api;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import tg.agriconnect.identity.application.AuthTokens;
import tg.agriconnect.identity.application.PasswordPolicy;
import tg.agriconnect.identity.domain.Limits;
import tg.agriconnect.identity.domain.OtpPurpose;
import tg.agriconnect.identity.domain.RoleCode;
import tg.agriconnect.identity.domain.User;

/** DTO des endpoints {@code /api/v1/auth}. Aucun champ n'est fixé par le serveur à la place du client. */
final class AuthDtos {

    private AuthDtos() {}

    @Schema(description = "Demande d'un code OTP par SMS")
    record OtpRequest(
            @Schema(example = "+22890123456") @NotBlank @Pattern(regexp = User.TOGO_PHONE_E164_REGEX)
            String phone,

            @NotNull OtpPurpose purpose) {}

    @Schema(description = "Inscription après vérification du numéro par OTP")
    record RegisterRequest(
            @Schema(example = "+22890123456") @NotBlank @Pattern(regexp = User.TOGO_PHONE_E164_REGEX)
            String phone,

            @Schema(example = "123456") @NotBlank @Pattern(regexp = "^\\d{6}$")
            String otp,

            @Schema(description = "8 à 128 caractères, pas un mot de passe courant", minLength = 8, maxLength = 128)
            @NotNull
            @Size(max = PasswordPolicy.MAX_LENGTH)
            String password,

            @Schema(example = "Kossi Mensah") @NotBlank @Size(max = Limits.DISPLAY_NAME_MAX)
            String displayName,

            @Schema(description = "Rôles libres : PRODUCER, BUYER, SUPPLIER, TRANSPORTER") @NotEmpty
            Set<@NotNull RoleCode> roles,

            @Schema(description = "Acceptation des CGU (obligatoire)") @AssertTrue
            boolean acceptTerms,

            @Schema(
                    description = "Identifiant de l'appareil (UUID généré à l'installation). "
                            + "Facultatif ; l'application mobile l'envoie toujours (ADR 0004).",
                    example = "0193a5e2-7c1d-7b3e-9f20-4a6c2d8e1f05")
            UUID deviceId,

            @Schema(example = "Tecno Spark 10") @Size(max = Limits.DEVICE_NAME_MAX)
            String deviceName) {

        @Override
        public String toString() {
            return "RegisterRequest[roles=" + roles + "]";
        }
    }

    @Schema(description = "Connexion par numéro et mot de passe")
    record LoginRequest(
            @Schema(example = "+22890123456") @NotBlank @Pattern(regexp = User.TOGO_PHONE_E164_REGEX)
            String phone,

            @NotNull @Size(max = PasswordPolicy.MAX_LENGTH) String password,

            @Schema(
                    description = "Identifiant de l'appareil (UUID généré à l'installation). "
                            + "Facultatif ; l'application mobile l'envoie toujours (ADR 0004).",
                    example = "0193a5e2-7c1d-7b3e-9f20-4a6c2d8e1f05")
            UUID deviceId,

            @Schema(example = "Tecno Spark 10") @Size(max = Limits.DEVICE_NAME_MAX)
            String deviceName) {

        @Override
        public String toString() {
            return "LoginRequest[]";
        }
    }

    @Schema(description = "Mot de passe oublié : nouveau mot de passe avec un code OTP PASSWORD_RESET")
    record PasswordResetRequest(
            @Schema(example = "+22890123456") @NotBlank @Pattern(regexp = User.TOGO_PHONE_E164_REGEX)
            String phone,

            @Schema(example = "123456") @NotBlank @Pattern(regexp = "^\\d{6}$")
            String otp,

            @Schema(description = "8 à 128 caractères, pas un mot de passe courant", minLength = 8, maxLength = 128)
            @NotNull
            @Size(max = PasswordPolicy.MAX_LENGTH)
            String newPassword) {

        @Override
        public String toString() {
            return "PasswordResetRequest[]";
        }
    }

    @Schema(description = "Échange d'un refresh token contre de nouveaux jetons (rotation)")
    record RefreshRequest(
            @NotBlank @Size(max = 128) String refreshToken,

            @Schema(
                    description = "Identifiant de l'appareil envoyé à la connexion. Sans lui, aucun rejeu "
                            + "n'est toléré (ADR 0004).",
                    example = "0193a5e2-7c1d-7b3e-9f20-4a6c2d8e1f05")
            UUID deviceId) {

        @Override
        public String toString() {
            return "RefreshRequest[]";
        }
    }

    @Schema(description = "Jetons de session. Le refresh token n'est utilisable qu'une fois.")
    record TokenResponse(
            @Schema(example = "Bearer") String tokenType,
            String accessToken,
            Instant accessTokenExpiresAt,
            String refreshToken,
            Instant refreshTokenExpiresAt,
            UUID userId,
            UUID sessionId) {

        static TokenResponse from(AuthTokens tokens) {
            return new TokenResponse(
                    "Bearer",
                    tokens.accessToken(),
                    tokens.accessTokenExpiresAt(),
                    tokens.refreshToken(),
                    tokens.refreshTokenExpiresAt(),
                    tokens.userId(),
                    tokens.sessionId());
        }

        @Override
        public String toString() {
            return "TokenResponse[userId=" + userId + ", sessionId=" + sessionId + "]";
        }
    }
}
