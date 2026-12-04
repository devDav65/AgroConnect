package tg.agriconnect.identity.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.OctetSequenceKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.UnaryOperator;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tg.agriconnect.IntegrationTest;
import tg.agriconnect.identity.application.PermissionResolver;

/** Vérification des access tokens : signature, émetteur, audience, dates ; droits issus des rôles. */
@IntegrationTest
class JwtSecurityIntegrationTest {

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JwtEncoder jwtEncoder;

    @Autowired
    PermissionResolver permissionResolver;

    private String token(JwtEncoder encoder, UnaryOperator<JwtClaimsSet.Builder> customize) {
        Instant now = Instant.now();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer("agriconnect")
                .audience(List.of("agriconnect-api"))
                .subject(UUID.randomUUID().toString())
                .issuedAt(now)
                .expiresAt(now.plusSeconds(900))
                .claim("sid", UUID.randomUUID().toString())
                .claim("roles", List.of("PRODUCER"));
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).keyId("k1").build();
        return encoder.encode(JwtEncoderParameters.from(
                        header, customize.apply(claims).build()))
                .getTokenValue();
    }

    private MvcTestResult getWith(String path, String token) {
        return mvc.get()
                .uri(path)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange();
    }

    private static void assertUnauthenticated(MvcTestResult result) {
        assertThat(result)
                .hasStatus(401)
                .hasHeader("WWW-Authenticate", "Bearer")
                .bodyJson()
                .extractingPath("$.code")
                .isEqualTo("UNAUTHENTICATED");
    }

    @Test
    void validTokenAuthenticatesTheRequest() {
        // Authentifié : l'endpoint inconnu répond 404 et non 401.
        assertThat(getWith("/api/v1/does-not-exist", token(jwtEncoder, c -> c))).hasStatus(404);
    }

    @Test
    void tokensWithWrongIssuerAudienceOrDatesAreRejected() {
        assertUnauthenticated(getWith("/api/v1/does-not-exist", token(jwtEncoder, c -> c.issuer("ailleurs"))));
        assertUnauthenticated(
                getWith("/api/v1/does-not-exist", token(jwtEncoder, c -> c.audience(List.of("autre-api")))));
        Instant past = Instant.now().minusSeconds(3600);
        assertUnauthenticated(getWith(
                "/api/v1/does-not-exist",
                token(jwtEncoder, c -> c.issuedAt(past.minusSeconds(900)).expiresAt(past))));
    }

    @Test
    void tokenSignedWithAnotherKeyOrMalformedIsRejected() {
        OctetSequenceKey otherKey = new OctetSequenceKey.Builder(new SecretKeySpec(
                        "une-autre-cle-de-32-octets-minimum!!".getBytes(StandardCharsets.UTF_8), "HmacSHA256"))
                .keyID("k1")
                .build();
        JwtEncoder attacker = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(otherKey)));
        assertUnauthenticated(getWith("/api/v1/does-not-exist", token(attacker, c -> c)));
        assertUnauthenticated(getWith("/api/v1/does-not-exist", "pas.un.jwt"));
    }

    @Test
    void invalidTokenIsRejectedEvenOnAPublicEndpoint() {
        assertThat(mvc.post()
                        .uri("/api/v1/auth/refresh")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer pas.un.jwt")
                        .contentType("application/json")
                        .content("{\"refreshToken\":\"x\"}"))
                .hasStatus(401);
    }

    @Test
    void authoritiesAreTheRolesAndTheirPermissions() {
        assertThat(permissionResolver.authorities(List.of("BUYER", "UNKNOWN_ROLE", "SUPPORT"), false))
                .extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder(
                        "ROLE_BUYER",
                        "profile:read",
                        "profile:update",
                        "session:read",
                        "session:revoke",
                        "purchase-request:create",
                        "negotiation:write",
                        "order:write",
                        "message:write",
                        "verification:request",
                        "report:create",
                        "rating:write",
                        "dispute:write");
        // Jeton utilisateur : un rôle interne n'ouvre rien (ADR 0005).
        assertThat(permissionResolver.authorities(List.of("SUPPORT"), false)).isEmpty();
        // Jeton admin : rôles internes seulement, plus l'accès à l'API du back-office.
        assertThat(permissionResolver.authorities(List.of("SUPPORT", "PRODUCER"), true))
                .extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder(
                        "ROLE_SUPPORT", "dashboard:read", "user:read", "dispute:manage", "ADMIN_API");
        assertThat(permissionResolver.authorities(List.of("PRODUCER"), true)).isEmpty();
    }
}
