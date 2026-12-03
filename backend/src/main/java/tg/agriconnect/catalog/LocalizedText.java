package tg.agriconnect.catalog;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Libellé d'un référentiel dans les langues de l'interface (ADR 0006). Le français est
 * obligatoire ; sans traduction éwé ({@code ee}) ou kabiyè ({@code kbp}), les clients affichent le
 * français.
 */
public record LocalizedText(
        @NotBlank @Size(max = LocalizedText.MAX_LENGTH) String fr,
        @Size(max = LocalizedText.MAX_LENGTH) String ee,
        @Size(max = LocalizedText.MAX_LENGTH) String kbp) {

    public static final int MAX_LENGTH = 80;
}
