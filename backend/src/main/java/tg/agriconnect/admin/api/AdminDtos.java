package tg.agriconnect.admin.api;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** DTO d'entrée du back-office ; les réponses sont les vues publiques du module identity. */
final class AdminDtos {

    private AdminDtos() {}

    @Schema(description = "Motif obligatoire d'une suspension, réactivation ou désactivation (consigné)")
    record ReasonRequest(
            @Schema(example = "Annonces frauduleuses signalées par plusieurs acheteurs", minLength = 3, maxLength = 500)
            @NotBlank
            @Size(min = 3, max = 500)
            String reason) {}
}
