package tg.agriconnect.identity.infrastructure;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.OctetSequenceKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import java.util.List;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import tg.agriconnect.identity.application.AuthProperties;
import tg.agriconnect.identity.application.PermissionResolver;
import tg.agriconnect.identity.application.TokenService;

/**
 * Beans de sécurité fournis par le module identity : JWT HS256 (émission, vérification de la
 * signature, de l'émetteur, de l'audience et des dates), conversion jeton → droits, et hachage
 * Argon2id des mots de passe (ADR 0003).
 */
@Configuration(proxyBeanMethods = false)
class SecurityBeans {

    @Bean
    JwtEncoder jwtEncoder(AuthProperties properties) {
        // La clé porte le même kid que l'en-tête des jetons : Nimbus sélectionne la clé par kid.
        OctetSequenceKey jwk = new OctetSequenceKey.Builder(signingKey(properties))
                .keyID(properties.jwtKeyId())
                .algorithm(JWSAlgorithm.HS256)
                .build();
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(jwk)));
    }

    @Bean
    JwtDecoder jwtDecoder(AuthProperties properties) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(signingKey(properties))
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(properties.issuer()),
                new JwtClaimValidator<List<String>>(
                        JwtClaimNames.AUD,
                        audience -> audience != null
                                && (audience.contains(properties.audience())
                                        || audience.contains(properties.adminAudience())))));
        return decoder;
    }

    /**
     * Nom de l'authentification = {@code sub} (lu par {@code CurrentActor}). Les droits dépendent de l'audience : un jeton
     * utilisateur n'ouvre jamais le back-office, un jeton admin jamais l'API utilisateur (ADR 0005).
     */
    @Bean
    Converter<Jwt, AbstractAuthenticationToken> jwtAuthenticationConverter(
            PermissionResolver permissions, AuthProperties properties) {
        return jwt -> {
            List<String> roles = jwt.getClaimAsStringList(TokenService.ROLES_CLAIM);
            List<String> audience = jwt.getAudience();
            boolean adminToken = audience != null && audience.contains(properties.adminAudience());
            return new JwtAuthenticationToken(
                    jwt, permissions.authorities(roles == null ? List.of() : roles, adminToken), jwt.getSubject());
        };
    }

    /** Argon2id, paramètres recommandés par Spring Security (m = 16 Mio, t = 2, p = 1). */
    @Bean
    PasswordEncoder passwordEncoder() {
        return Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    }

    private static SecretKey signingKey(AuthProperties properties) {
        return new SecretKeySpec(properties.jwtSecretBytes(), "HmacSHA256");
    }
}
