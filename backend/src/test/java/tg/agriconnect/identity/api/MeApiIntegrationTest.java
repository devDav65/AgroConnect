package tg.agriconnect.identity.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tg.agriconnect.IntegrationTest;
import tg.agriconnect.RecordingSmsSender;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** {@code /api/v1/me} et {@code /api/v1/auth/password-reset} : nominal, validation, autorisation. */
@IntegrationTest
class MeApiIntegrationTest {

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JsonMapper json;

    @Autowired
    RecordingSmsSender sms;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    JwtEncoder jwtEncoder;

    AuthApiTestSupport api;

    @BeforeEach
    void setUp() {
        api = new AuthApiTestSupport(mvc, json, sms);
    }

    private static void assertProblem(MvcTestResult result, int status, String code) {
        assertThat(result).hasStatus(status).bodyJson().extractingPath("$.code").isEqualTo(code);
    }

    /** Jeton valide d'un compte qui n'a que des rôles sans permission utilisateur. */
    private String internalRoleToken() {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("agriconnect")
                .audience(List.of("agriconnect-api"))
                .subject(UUID.randomUUID().toString())
                .issuedAt(now)
                .expiresAt(now.plusSeconds(900))
                .claim("sid", UUID.randomUUID().toString())
                .claim("roles", List.of("SUPPORT"))
                .build();
        return jwtEncoder
                .encode(JwtEncoderParameters.from(
                        JwsHeader.with(MacAlgorithm.HS256).keyId("k1").build(), claims))
                .getTokenValue();
    }

    private static String access(JsonNode tokens) {
        return tokens.get("accessToken").asString();
    }

    private MvcTestResult refresh(JsonNode tokens) {
        return api.post(
                "/api/v1/auth/refresh",
                Map.of("refreshToken", tokens.get("refreshToken").asString()));
    }

    // --- Profil --------------------------------------------------------------------------------

    @Test
    void readsOwnProfile() {
        String phone = AuthApiTestSupport.randomPhone();
        JsonNode tokens = api.register(phone);

        MvcTestResult result = api.call(HttpMethod.GET, "/api/v1/me", null, access(tokens));

        assertThat(result).hasStatusOk();
        JsonNode me = api.body(result);
        assertThat(me.get("id").asString()).isEqualTo(tokens.get("userId").asString());
        assertThat(me.get("phone").asString()).isEqualTo(phone);
        assertThat(me.get("displayName").asString()).isEqualTo("Akossiwa Agbeko");
        assertThat(me.get("roles").toString()).isEqualTo("[\"PRODUCER\"]");
        assertThat(me.get("accountStatus").asString()).isEqualTo("ACTIVE");
        assertThat(me.get("verificationStatus").asString()).isEqualTo("UNVERIFIED");
        assertThat(me.has("passwordHash")).isFalse();
    }

    @Test
    void updatesDisplayNameOnlyWhenProvided() {
        JsonNode tokens = api.register(AuthApiTestSupport.randomPhone());

        assertThat(api.call(HttpMethod.PATCH, "/api/v1/me", Map.of("displayName", "  Yao Koffi "), access(tokens)))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.displayName")
                .isEqualTo("Yao Koffi");
        assertThat(api.call(HttpMethod.PATCH, "/api/v1/me", Map.of(), access(tokens)))
                .bodyJson()
                .extractingPath("$.displayName")
                .isEqualTo("Yao Koffi");
        assertProblem(
                api.call(HttpMethod.PATCH, "/api/v1/me", Map.of("displayName", "   "), access(tokens)),
                400,
                "VALIDATION_FAILED");
    }

    @Test
    void profileRequiresAuthenticationAndPermission() {
        assertProblem(api.call(HttpMethod.GET, "/api/v1/me", null, null), 401, "UNAUTHENTICATED");
        assertProblem(api.call(HttpMethod.GET, "/api/v1/me", null, internalRoleToken()), 403, "ACCESS_DENIED");
        assertProblem(
                api.call(HttpMethod.PATCH, "/api/v1/me", Map.of("displayName", "X"), internalRoleToken()),
                403,
                "ACCESS_DENIED");
    }

    // --- Changement de mot de passe -------------------------------------------------------------

    @Test
    void changingPasswordRevokesOtherSessionsButKeepsTheCurrentOne() {
        String phone = AuthApiTestSupport.randomPhone();
        JsonNode current = api.register(phone);
        JsonNode otherDevice = api.login(phone, AuthApiTestSupport.STRONG_PASSWORD);
        String newPassword = AuthApiTestSupport.CHANGED_PASSWORD;

        assertThat(api.call(
                        HttpMethod.PUT,
                        "/api/v1/me/password",
                        Map.of("currentPassword", AuthApiTestSupport.STRONG_PASSWORD, "newPassword", newPassword),
                        access(current)))
                .hasStatus(204);

        assertProblem(refresh(otherDevice), 401, "INVALID_REFRESH_TOKEN");
        assertThat(refresh(current)).hasStatusOk();
        assertProblem(
                api.post("/api/v1/auth/login", Map.of("phone", phone, "password", AuthApiTestSupport.STRONG_PASSWORD)),
                401,
                "INVALID_CREDENTIALS");
        api.login(phone, newPassword);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM audit_logs WHERE action = 'PASSWORD_CHANGED' AND actor_id = ?",
                        Integer.class,
                        UUID.fromString(current.get("userId").asString())))
                .isOne();
    }

    @Test
    void changingPasswordChecksTheCurrentOneAndThePolicy() {
        String phone = AuthApiTestSupport.randomPhone();
        JsonNode tokens = api.register(phone);

        assertProblem(
                api.call(
                        HttpMethod.PUT,
                        "/api/v1/me/password",
                        Map.of("currentPassword", "pas-le-bon", "newPassword", AuthApiTestSupport.CHANGED_PASSWORD),
                        access(tokens)),
                400,
                "CURRENT_PASSWORD_INVALID");
        assertProblem(
                api.call(
                        HttpMethod.PUT,
                        "/api/v1/me/password",
                        Map.of("currentPassword", AuthApiTestSupport.STRONG_PASSWORD, "newPassword", "password"),
                        access(tokens)),
                400,
                "PASSWORD_TOO_WEAK");
        assertProblem(
                api.call(
                        HttpMethod.PUT,
                        "/api/v1/me/password",
                        Map.of("currentPassword", "x", "newPassword", AuthApiTestSupport.CHANGED_PASSWORD),
                        internalRoleToken()),
                403,
                "ACCESS_DENIED");
    }

    // --- Sessions ------------------------------------------------------------------------------

    @Test
    void listsActiveSessionsAndRevokesOne() {
        String phone = AuthApiTestSupport.randomPhone();
        JsonNode current = api.register(phone);
        JsonNode lost = api.login(phone, AuthApiTestSupport.STRONG_PASSWORD);

        JsonNode list = api.body(api.call(HttpMethod.GET, "/api/v1/me/sessions", null, access(current)));
        assertThat(list).hasSize(2);
        assertThat(list.valueStream()
                        .filter(s -> s.get("current").asBoolean())
                        .map(s -> s.get("id").asString()))
                .containsExactly(current.get("sessionId").asString());

        assertThat(api.call(
                        HttpMethod.DELETE,
                        "/api/v1/me/sessions/" + lost.get("sessionId").asString(),
                        null,
                        access(current)))
                .hasStatus(204);

        assertProblem(refresh(lost), 401, "INVALID_REFRESH_TOKEN");
        assertThat(api.body(api.call(HttpMethod.GET, "/api/v1/me/sessions", null, access(current))))
                .hasSize(1);
    }

    @Test
    void sessionOfAnotherUserIsNotFound() {
        JsonNode alice = api.register(AuthApiTestSupport.randomPhone());
        JsonNode bob = api.register(AuthApiTestSupport.randomPhone());

        assertProblem(
                api.call(
                        HttpMethod.DELETE,
                        "/api/v1/me/sessions/" + bob.get("sessionId").asString(),
                        null,
                        access(alice)),
                404,
                "SESSION_NOT_FOUND");
        assertThat(refresh(bob)).hasStatusOk();
        assertProblem(
                api.call(HttpMethod.DELETE, "/api/v1/me/sessions/" + UUID.randomUUID(), null, access(alice)),
                404,
                "SESSION_NOT_FOUND");
    }

    @Test
    void sessionsRequireAuthenticationAndPermission() {
        assertProblem(api.call(HttpMethod.GET, "/api/v1/me/sessions", null, null), 401, "UNAUTHENTICATED");
        assertProblem(api.call(HttpMethod.GET, "/api/v1/me/sessions", null, internalRoleToken()), 403, "ACCESS_DENIED");
        assertProblem(
                api.call(HttpMethod.DELETE, "/api/v1/me/sessions/" + UUID.randomUUID(), null, internalRoleToken()),
                403,
                "ACCESS_DENIED");
    }

    // --- Mot de passe oublié -------------------------------------------------------------------

    @Test
    void passwordResetWithOtpRevokesAllSessions() {
        String phone = AuthApiTestSupport.randomPhone();
        JsonNode session1 = api.register(phone);
        JsonNode session2 = api.login(phone, AuthApiTestSupport.STRONG_PASSWORD);
        String otp = api.requestOtp(phone, "PASSWORD_RESET");
        String newPassword = AuthApiTestSupport.RESET_PASSWORD;

        assertProblem(
                api.post("/api/v1/auth/password-reset", Map.of("phone", phone, "otp", otp, "newPassword", "password")),
                400,
                "PASSWORD_TOO_WEAK");
        assertThat(api.post(
                        "/api/v1/auth/password-reset", Map.of("phone", phone, "otp", otp, "newPassword", newPassword)))
                .hasStatus(204);

        assertProblem(refresh(session1), 401, "INVALID_REFRESH_TOKEN");
        assertProblem(refresh(session2), 401, "INVALID_REFRESH_TOKEN");
        api.login(phone, newPassword);
        assertThat(jdbc.queryForObject(
                        "SELECT after_state->>'revokedSessions' FROM audit_logs WHERE action = 'PASSWORD_RESET'"
                                + " AND actor_id = ?",
                        String.class,
                        UUID.fromString(session1.get("userId").asString())))
                .isEqualTo("2");
    }

    @Test
    void passwordResetForAnUnknownNumberFailsLikeAnExpiredCode() {
        String phone = AuthApiTestSupport.randomPhone();
        assertThat(api.post("/api/v1/auth/otp", Map.of("phone", phone, "purpose", "PASSWORD_RESET")))
                .hasStatus(202);

        assertProblem(
                api.post(
                        "/api/v1/auth/password-reset",
                        Map.of("phone", phone, "otp", "123456", "newPassword", AuthApiTestSupport.RESET_PASSWORD)),
                400,
                "OTP_EXPIRED");
        assertThat(sms.sentTo(phone)).isEmpty();
    }
}
