package tg.agriconnect.identity.application;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.time.Duration;
import java.util.Base64;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Configuration des OTP (CLAUDE.md §5, ADR 0003).
 *
 * @param pepper clé HMAC en Base64, 32 octets minimum ({@code OTP_PEPPER})
 * @param ttl durée de validité d'un code
 * @param maxAttempts essais autorisés par code
 * @param resendDelay délai minimal entre deux demandes pour un même numéro et un même usage
 */
@Validated
@ConfigurationProperties(prefix = "app.otp")
public record OtpProperties(
        @NotBlank String pepper,
        @DefaultValue("5m") Duration ttl,
        @DefaultValue("5") @Min(1) @Max(10) int maxAttempts,
        @DefaultValue("60s") Duration resendDelay) {

    /** Clé HMAC décodée ; le démarrage échoue si elle est absente, mal encodée ou trop courte. */
    byte[] pepperBytes() {
        byte[] key;
        try {
            key = Base64.getDecoder().decode(pepper.strip());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("OTP_PEPPER doit être encodé en Base64", e);
        }
        if (key.length < 32) {
            throw new IllegalStateException("OTP_PEPPER doit faire au moins 32 octets (openssl rand -base64 32)");
        }
        return key;
    }
}
