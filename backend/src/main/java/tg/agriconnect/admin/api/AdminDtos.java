package tg.agriconnect.admin.api;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import tg.agriconnect.identity.domain.RoleCode;

/** DTO d'entrée du back-office ; les réponses sont les vues publiques du module identity. */
final class AdminDtos {

    private AdminDtos() {}

    @Schema(description = "Motif obligatoire d'une suspension, réactivation ou désactivation (consigné)")
    record ReasonRequest(
            @Schema(example = "Annonces frauduleuses signalées par plusieurs acheteurs", minLength = 3, maxLength = 500)
            @NotBlank
            @Size(min = 3, max = 500)
            String reason) {}

    @Schema(description = "Nouveau compte interne : un mot de passe temporaire est généré par le serveur")
    record CreateAdminRequest(
            @Schema(example = "+22890123456") @NotBlank @Pattern(regexp = "^\\+228\\d{8}$")
            String phone,

            @Schema(example = "Afi Mensah") @NotBlank @Size(max = 100)
            String displayName,

            @Schema(description = "SUPER_ADMIN, ADMIN, MODERATOR ou SUPPORT") @NotNull
            RoleCode role) {}

    @Schema(description = "Nouveau rôle interne")
    record AdminRoleRequest(
            @Schema(description = "SUPER_ADMIN, ADMIN, MODERATOR ou SUPPORT") @NotNull
            RoleCode role) {}
}
