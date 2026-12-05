package tg.agriconnect;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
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
 * Appels de l'API utilisateur pour les tests des modules métier (photos, annonces). Les jetons
 * sont signés directement : le parcours de connexion est couvert par les tests de l'identité.
 */
public final class UserApiTestSupport {

    private final MockMvcTester mvc;
    private final JsonMapper json;
    private final JwtEncoder jwtEncoder;
    private final UserRepository users;
    private final String clientIp = "198.18." + ThreadLocalRandom.current().nextInt(0, 256) + "."
            + ThreadLocalRandom.current().nextInt(1, 255);

    public UserApiTestSupport(MockMvcTester mvc, JsonMapper json, JwtEncoder jwtEncoder, UserRepository users) {
        this.mvc = mvc;
        this.json = json;
        this.jwtEncoder = jwtEncoder;
        this.users = users;
    }

    public static String randomPhone() {
        return "+228" + ThreadLocalRandom.current().nextInt(10_000_000, 100_000_000);
    }

    public User newUser(String displayName, RoleCode... roles) {
        return users.saveAndFlush(User.selfRegister(randomPhone(), displayName, Set.of(roles), Instant.now()));
    }

    /** Jeton de l'application utilisateur pour un utilisateur existant. */
    public String token(User user) {
        return token(user, UUID.randomUUID());
    }

    /** Jeton porteur de la session {@code sessionId} (claim {@code sid}). */
    public String token(User user, UUID sessionId) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("agriconnect")
                .audience(List.of("agriconnect-api"))
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(now.plusSeconds(600))
                .claim("sid", sessionId.toString())
                .claim("roles", user.roleCodes().stream().map(Enum::name).toList())
                .build();
        return jwtEncoder
                .encode(JwtEncoderParameters.from(
                        JwsHeader.with(MacAlgorithm.HS256).keyId("k1").build(), claims))
                .getTokenValue();
    }

    /** Nouvel utilisateur et son jeton. */
    public String tokenFor(RoleCode... roles) {
        return token(newUser("Test " + roles[0], roles));
    }

    public MvcTestResult call(HttpMethod method, String uri, Object body, String token) {
        return call(method, uri, body, token, Map.of());
    }

    public MvcTestResult call(HttpMethod method, String uri, Object body, String token, Map<String, String> headers) {
        var request = mvc.method(method).uri(uri).with(r -> {
            r.setRemoteAddr(clientIp);
            return r;
        });
        if (token != null) {
            request = request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        for (Map.Entry<String, String> header : headers.entrySet()) {
            request = request.header(header.getKey(), header.getValue());
        }
        if (body != null) {
            request = request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return request.exchange();
    }

    public MvcTestResult get(String uri, String token) {
        return call(HttpMethod.GET, uri, null, token);
    }

    public JsonNode body(MvcTestResult result) {
        try {
            return json.readTree(result.getResponse().getContentAsString());
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }
}
