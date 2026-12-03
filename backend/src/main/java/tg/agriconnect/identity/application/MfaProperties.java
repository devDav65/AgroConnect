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
 * MFA TOTP du back-office (ADR 0005).
 *
 * @param encryptionKey clé AES-256 des secrets TOTP en Base64, exactement 32 octets ({@code
 *     MFA_ENCRYPTION_KEY})
 * @param issuer émetteur affiché par l'application d'authentification
 * @param challengeTtl durée de vie d'un défi de connexion admin
 * @param maxAttempts codes faux tolérés par défi
 */
@Validated
@ConfigurationProperties(prefix = "app.mfa")
public record MfaProperties(
        @NotBlank String encryptionKey,
        @DefaultValue("AgriConnect") @NotBlank String issuer,
        @DefaultValue("5m") Duration challengeTtl,
        @DefaultValue("5") @Min(1) @Max(10) int maxAttempts) {

    /** Clé décodée ; le démarrage échoue si elle est absente, mal encodée ou de mauvaise taille. */
    byte[] encryptionKeyBytes() {
        byte[] key;
        try {
            key = Base64.getDecoder().decode(encryptionKey.strip());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("MFA_ENCRYPTION_KEY doit être encodé en Base64", e);
        }
        if (key.length != 32) {
            throw new IllegalStateException("MFA_ENCRYPTION_KEY doit faire 32 octets (openssl rand -base64 32)");
        }
        return key;
    }
}
