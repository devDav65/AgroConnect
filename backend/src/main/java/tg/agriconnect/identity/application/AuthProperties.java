package tg.agriconnect.identity.application;

import jakarta.validation.constraints.NotBlank;
import java.time.Duration;
import java.util.Base64;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Configuration de l'authentification (ADR 0003).
 *
 * @param jwtSecret clé HMAC des access tokens en Base64, 32 octets minimum ({@code JWT_SECRET})
 * @param jwtKeyId identifiant de la clé ({@code kid}), pour une rotation future
 * @param issuer émetteur ({@code iss}) vérifié à chaque requête
 * @param audience audience ({@code aud}) vérifiée à chaque requête
 * @param accessTokenTtl durée de vie d'un access token
 * @param refreshTokenTtl durée de vie d'un refresh token (renouvelée à chaque rotation)
 * @param refreshGracePeriod rejeu toléré d'un refresh token après sa rotation (ADR 0004)
 * @param adminAudience audience des jetons du back-office (ADR 0005)
 * @param adminAccessTokenTtl durée de vie d'un access token admin
 * @param adminSessionAbsoluteTtl durée maximale d'une session admin
 * @param adminSessionIdleTimeout inactivité maximale d'une session admin (contrôlée au rafraîchissement)
 * @param termsVersion version des CGU acceptées à l'inscription (enregistrée dans {@code consents})
 */
@Validated
@ConfigurationProperties(prefix = "app.auth")
public record AuthProperties(
        @NotBlank String jwtSecret,
        @DefaultValue("k1") String jwtKeyId,
        @DefaultValue("agriconnect") String issuer,
        @DefaultValue("agriconnect-api") String audience,
        @DefaultValue("15m") Duration accessTokenTtl,
        @DefaultValue("30d") Duration refreshTokenTtl,
        @DefaultValue("60s") Duration refreshGracePeriod,
        @DefaultValue("agriconnect-admin") String adminAudience,
        @DefaultValue("10m") Duration adminAccessTokenTtl,
        @DefaultValue("8h") Duration adminSessionAbsoluteTtl,
        @DefaultValue("30m") Duration adminSessionIdleTimeout,
        @NotBlank String termsVersion) {

    /** Clé décodée ; le démarrage échoue si elle est mal encodée ou trop courte. */
    public byte[] jwtSecretBytes() {
        byte[] key;
        try {
            key = Base64.getDecoder().decode(jwtSecret.strip());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("JWT_SECRET doit être encodé en Base64", e);
        }
        if (key.length < 32) {
            throw new IllegalStateException("JWT_SECRET doit faire au moins 32 octets (openssl rand -base64 32)");
        }
        return key;
    }
}
