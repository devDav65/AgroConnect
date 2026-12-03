package tg.agriconnect.identity.api;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import tg.agriconnect.identity.application.PasswordPolicy;
import tg.agriconnect.identity.domain.AccountStatus;
import tg.agriconnect.identity.domain.Limits;
import tg.agriconnect.identity.domain.RoleCode;
import tg.agriconnect.identity.domain.User;
import tg.agriconnect.identity.domain.UserSession;
import tg.agriconnect.identity.domain.VerificationStatus;

/** DTO des endpoints {@code /api/v1/me}. */
final class MeDtos {

    private MeDtos() {}

    @Schema(description = "Profil de l'utilisateur connecté")
    record MeResponse(
            UUID id,
            @Schema(example = "+22890123456") String phone,
            @Schema(example = "Kossi Mensah") String displayName,
            Set<RoleCode> roles,
            AccountStatus accountStatus,
            VerificationStatus verificationStatus,
            Instant phoneVerifiedAt,
            Instant createdAt) {

        static MeResponse from(User user) {
            return new MeResponse(
                    user.getId(),
                    user.getPhoneE164(),
                    user.getDisplayName(),
                    user.roleCodes(),
                    user.getAccountStatus(),
                    user.getVerificationStatus(),
                    user.getPhoneVerifiedAt(),
                    user.getCreatedAt());
        }
    }

    @Schema(description = "Modification du profil ; un champ absent reste inchangé")
    record UpdateProfileRequest(
            @Schema(example = "Kossi Mensah")
            @Size(min = 1, max = Limits.DISPLAY_NAME_MAX)
            @Pattern(regexp = ".*\\S.*", message = "ne doit pas être vide")
            String displayName) {}

    @Schema(description = "Changement de mot de passe (les autres sessions sont révoquées)")
    record ChangePasswordRequest(
            @NotNull @Size(max = PasswordPolicy.MAX_LENGTH) String currentPassword,

            @Schema(description = "8 à 128 caractères, pas un mot de passe courant", minLength = 8, maxLength = 128)
            @NotNull
            @Size(max = PasswordPolicy.MAX_LENGTH)
            String newPassword) {

        @Override
        public String toString() {
            return "ChangePasswordRequest[]";
        }
    }

    @Schema(description = "Session active sur un appareil")
    record SessionResponse(
            UUID id,
            @Schema(example = "Tecno Spark 10") String deviceName,
            String userAgent,
            Instant createdAt,
            Instant lastUsedAt,

            @Schema(description = "Session de la requête en cours")
            boolean current) {

        static List<SessionResponse> from(List<UserSession> sessions, UUID currentSessionId) {
            return sessions.stream()
                    .map(s -> new SessionResponse(
                            s.getId(),
                            s.getDeviceName(),
                            s.getUserAgent(),
                            s.getCreatedAt(),
                            s.getLastUsedAt(),
                            s.getId().equals(currentSessionId)))
                    .toList();
        }
    }
}
