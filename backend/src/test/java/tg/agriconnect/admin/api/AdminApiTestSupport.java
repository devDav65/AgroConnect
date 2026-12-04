package tg.agriconnect.admin.api;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tg.agriconnect.identity.domain.RoleCode;
import tg.agriconnect.identity.domain.User;
import tg.agriconnect.identity.infrastructure.UserRepository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Appels de l'API du back-office pour les tests. Les jetons admin sont signés directement (le
 * parcours de connexion MFA est couvert par AdminAuthApiIntegrationTest).
 */
final class AdminApiTestSupport {

    static final List<RoleCode> INTERNAL_ROLES =
            List.of(RoleCode.SUPER_ADMIN, RoleCode.ADMIN, RoleCode.MODERATOR, RoleCode.SUPPORT);

    private final MockMvcTester mvc;
    private final JsonMapper json;
    private final JwtEncoder jwtEncoder;
    private final UserRepository users;
    private final String clientIp = "198.19." + ThreadLocalRandom.current().nextInt(0, 256) + "."
            + ThreadLocalRandom.current().nextInt(1, 255);

    AdminApiTestSupport(MockMvcTester mvc, JsonMapper json, JwtEncoder jwtEncoder, UserRepository users) {
        this.mvc = mvc;
        this.json = json;
        this.jwtEncoder = jwtEncoder;
        this.users = users;
    }

    static String randomPhone() {
        return "+228" + ThreadLocalRandom.current().nextInt(10_000_000, 100_000_000);
    }

    User newUser(String displayName, RoleCode... roles) {
        return users.saveAndFlush(User.selfRegister(randomPhone(), displayName, Set.of(roles), Instant.now()));
    }

    User newInternal(RoleCode role) {
        return users.saveAndFlush(User.createInternal(randomPhone(), "Équipe " + role, role, null, Instant.now()));
    }

    /** Jeton admin (audience du back-office) pour un compte interne existant. */
    String adminToken(User admin) {
        return token(
                admin.getId(),
                "agriconnect-admin",
                admin.roleCodes().stream().map(Enum::name).toList());
    }

    /** Jeton admin pour un rôle, avec un compte interne créé pour l'occasion. */
    String adminToken(RoleCode role) {
        return adminToken(newInternal(role));
    }

    /** Jeton de l'application utilisateur (audience utilisateur). */
    String userToken(User user) {
        return token(
                user.getId(),
                "agriconnect-api",
                user.roleCodes().stream().map(Enum::name).toList());
    }

    private String token(UUID subject, String audience, List<String> roles) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("agriconnect")
                .audience(List.of(audience))
                .subject(subject.toString())
                .issuedAt(now)
                .expiresAt(now.plusSeconds(600))
                .claim("sid", UUID.randomUUID().toString())
                .claim("roles", roles)
                .build();
        return jwtEncoder
                .encode(JwtEncoderParameters.from(
                        JwsHeader.with(MacAlgorithm.HS256).keyId("k1").build(), claims))
                .getTokenValue();
    }

    /** Adresse IP de tous les appels de cette instance (contrôlée dans le journal d'audit). */
    String clientIp() {
        return clientIp;
    }

    /**
     * Dernière entrée d'audit d'une action sur une cible : {@code actor}, {@code ip},
     * {@code before} et {@code after} (JSON en texte).
     */
    static Map<String, Object> lastAudit(JdbcTemplate jdbc, String action, Object targetId) {
        return jdbc.queryForMap("""
                SELECT actor_id AS actor, host(ip_address) AS ip,
                       before_state::text AS before, after_state::text AS after
                FROM audit_logs WHERE action = ? AND target_id = ?::uuid
                ORDER BY occurred_at DESC LIMIT 1
                """, action, targetId.toString());
    }

    MvcTestResult call(HttpMethod method, String uri, Map<String, ?> body, String token) {
        var request = mvc.method(method).uri(uri).with(r -> {
            r.setRemoteAddr(clientIp);
            return r;
        });
        if (token != null) {
            request = request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        if (body != null) {
            request = request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return request.exchange();
    }

    MvcTestResult get(String uri, String token) {
        return call(HttpMethod.GET, uri, null, token);
    }

    JsonNode body(MvcTestResult result) {
        try {
            return json.readTree(result.getResponse().getContentAsString());
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }
}
