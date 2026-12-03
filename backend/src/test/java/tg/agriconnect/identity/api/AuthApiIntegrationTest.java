package tg.agriconnect.identity.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tg.agriconnect.IntegrationTest;
import tg.agriconnect.RecordingSmsSender;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Parcours complets de l'API d'authentification (inscription, connexion, rotation, déconnexion). */
@IntegrationTest
class AuthApiIntegrationTest {

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JsonMapper json;

    @Autowired
    RecordingSmsSender sms;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    JwtDecoder jwtDecoder;

    AuthApiTestSupport api;

    @BeforeEach
    void setUp() {
        api = new AuthApiTestSupport(mvc, json, sms);
    }

    private static void assertProblem(MvcTestResult result, int status, String code) {
        assertThat(result).contentType().isCompatibleWith("application/problem+json");
        assertThat(result).hasStatus(status).bodyJson().extractingPath("$.code").isEqualTo(code);
    }

    private String auditActions(UUID userId) {
        return String.join(
                ",",
                jdbc.queryForList(
                        "SELECT action FROM audit_logs WHERE actor_id = ? OR target_id = ? ORDER BY occurred_at",
                        String.class,
                        userId,
                        userId));
    }

    // --- Inscription ---------------------------------------------------------------------------

    @Test
    void registrationCreatesUserConsentSessionAndSignedTokens() {
        String phone = AuthApiTestSupport.randomPhone();
        String otp = api.requestSignupOtp(phone);

        MvcTestResult result = api.post(
                "/api/v1/auth/register",
                api.registerBody(phone, otp, AuthApiTestSupport.STRONG_PASSWORD, List.of("PRODUCER", "BUYER")));

        assertThat(result).hasStatus(201).hasHeader("Location", "/api/v1/me");
        JsonNode tokens = api.body(result);
        UUID userId = UUID.fromString(tokens.get("userId").asString());
        UUID sessionId = UUID.fromString(tokens.get("sessionId").asString());
        assertThat(tokens.get("tokenType").asString()).isEqualTo("Bearer");
        assertThat(tokens.get("refreshToken").asString()).hasSize(43);

        Jwt jwt = jwtDecoder.decode(tokens.get("accessToken").asString());
        assertThat(jwt.getSubject()).isEqualTo(userId.toString());
        assertThat(jwt.getClaimAsString("sid")).isEqualTo(sessionId.toString());
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("BUYER", "PRODUCER");
        assertThat(jwt.getAudience()).containsExactly("agriconnect-api");
        assertThat(jwt.getHeaders()).containsEntry("kid", "k1");
        assertThat(jwt.getExpiresAt()).isEqualTo(jwt.getIssuedAt().plusSeconds(15 * 60));

        assertThat(jdbc.queryForObject(
                        "SELECT password_hash FROM user_credentials WHERE user_id = ?", String.class, userId))
                .startsWith("$argon2id$");
        assertThat(jdbc.queryForMap(
                        "SELECT consent_type, document_version, host(ip_address) AS ip FROM consents WHERE user_id = ?",
                        userId))
                .containsEntry("consent_type", "TERMS_OF_SERVICE")
                .containsEntry("document_version", "draft-2026-12")
                .containsKey("ip");
        assertThat(jdbc.queryForObject(
                        "SELECT device_name FROM user_sessions WHERE id = ? AND user_id = ?",
                        String.class,
                        sessionId,
                        userId))
                .isEqualTo("Tecno Spark 10");
        assertThat(auditActions(userId)).isEqualTo("USER_REGISTERED");
    }

    @Test
    void weakPasswordIsRejectedWithoutConsumingTheOtp() {
        String phone = AuthApiTestSupport.randomPhone();
        String otp = api.requestSignupOtp(phone);

        MvcTestResult weak =
                api.post("/api/v1/auth/register", api.registerBody(phone, otp, "password", List.of("PRODUCER")));

        assertProblem(weak, 400, "PASSWORD_TOO_WEAK");
        assertThat(weak).bodyJson().extractingPath("$.reason").isEqualTo("TOO_COMMON");
        assertThat(api.post(
                        "/api/v1/auth/register",
                        api.registerBody(phone, otp, AuthApiTestSupport.STRONG_PASSWORD, List.of("PRODUCER"))))
                .hasStatus(201);
    }

    @Test
    void adminGrantedOrInternalRolesCannotBeChosenAtSignup() {
        String phone = AuthApiTestSupport.randomPhone();
        String otp = api.requestSignupOtp(phone);

        for (String role : List.of("EXPERT", "FINANCIAL_PARTNER", "COOPERATIVE_MANAGER", "SUPER_ADMIN")) {
            assertProblem(
                    api.post(
                            "/api/v1/auth/register",
                            api.registerBody(phone, otp, AuthApiTestSupport.STRONG_PASSWORD, List.of("BUYER", role))),
                    400,
                    "ROLE_NOT_SELF_ASSIGNABLE");
        }
    }

    @Test
    void registrationInputIsValidated() {
        String phone = AuthApiTestSupport.randomPhone();
        String otp = api.requestSignupOtp(phone);
        Map<String, Object> noTerms =
                api.registerBody(phone, otp, AuthApiTestSupport.STRONG_PASSWORD, List.of("BUYER"));
        noTerms.put("acceptTerms", false);
        Map<String, Object> badPhone =
                api.registerBody("90123456", otp, AuthApiTestSupport.STRONG_PASSWORD, List.of("BUYER"));
        Map<String, Object> noRole = api.registerBody(phone, otp, AuthApiTestSupport.STRONG_PASSWORD, List.of());

        for (Map<String, Object> body : List.of(noTerms, badPhone, noRole)) {
            assertProblem(api.post("/api/v1/auth/register", body), 400, "VALIDATION_FAILED");
        }
        assertProblem(
                api.post(
                        "/api/v1/auth/register",
                        api.registerBody(phone, otp, AuthApiTestSupport.STRONG_PASSWORD, List.of("HACKER"))),
                400,
                "MALFORMED_REQUEST");
    }

    @Test
    void wrongOtpIsRejected() {
        String phone = AuthApiTestSupport.randomPhone();
        String otp = api.requestSignupOtp(phone);
        String wrong = otp.equals("000000") ? "111111" : "000000";

        MvcTestResult result = api.post(
                "/api/v1/auth/register",
                api.registerBody(phone, wrong, AuthApiTestSupport.STRONG_PASSWORD, List.of("BUYER")));

        assertProblem(result, 400, "OTP_INVALID");
        assertThat(result).bodyJson().extractingPath("$.remainingAttempts").isEqualTo(4);
    }

    // --- Connexion -----------------------------------------------------------------------------

    @Test
    void loginOpensANewSession() {
        String phone = AuthApiTestSupport.randomPhone();
        JsonNode registered = api.register(phone);

        JsonNode loggedIn = api.login(phone, AuthApiTestSupport.STRONG_PASSWORD);

        assertThat(loggedIn.get("userId").asString())
                .isEqualTo(registered.get("userId").asString());
        assertThat(loggedIn.get("sessionId").asString())
                .isNotEqualTo(registered.get("sessionId").asString());
        UUID userId = UUID.fromString(loggedIn.get("userId").asString());
        assertThat(jdbc.queryForObject(
                        "SELECT last_login_at FROM users WHERE id = ?", java.sql.Timestamp.class, userId))
                .isNotNull();
        assertThat(auditActions(userId)).endsWith("LOGIN_SUCCEEDED");
    }

    @Test
    void wrongPasswordAndUnknownPhoneGiveTheSameErrorAndAreAudited() {
        String phone = AuthApiTestSupport.randomPhone();
        UUID userId = UUID.fromString(api.register(phone).get("userId").asString());

        MvcTestResult wrongPassword =
                api.post("/api/v1/auth/login", Map.of("phone", phone, "password", "pas-le-bon-mot"));
        MvcTestResult unknownPhone = api.post(
                "/api/v1/auth/login",
                Map.of("phone", AuthApiTestSupport.randomPhone(), "password", AuthApiTestSupport.STRONG_PASSWORD));

        assertProblem(wrongPassword, 401, "INVALID_CREDENTIALS");
        assertProblem(unknownPhone, 401, "INVALID_CREDENTIALS");
        assertThat(api.body(wrongPassword).get("detail").asString())
                .isEqualTo(api.body(unknownPhone).get("detail").asString());
        assertThat(auditActions(userId)).endsWith("LOGIN_FAILED");
        assertThat(jdbc.queryForObject(
                        "SELECT after_state->>'phone' FROM audit_logs WHERE target_id = ? AND action = 'LOGIN_FAILED'",
                        String.class,
                        userId))
                .doesNotContain(phone.substring(4, 10));
    }

    @Test
    void suspendedAccountCannotLogIn() {
        String phone = AuthApiTestSupport.randomPhone();
        UUID userId = UUID.fromString(api.register(phone).get("userId").asString());
        jdbc.update("UPDATE users SET account_status = 'SUSPENDED' WHERE id = ?", userId);

        assertProblem(
                api.post("/api/v1/auth/login", Map.of("phone", phone, "password", AuthApiTestSupport.STRONG_PASSWORD)),
                403,
                "ACCOUNT_SUSPENDED");
        assertThat(auditActions(userId)).endsWith("LOGIN_REFUSED");
    }

    @Test
    void internalAccountCannotUseTheUserLogin() {
        String phone = AuthApiTestSupport.randomPhone();
        UUID userId = UUID.fromString(api.register(phone).get("userId").asString());
        jdbc.update("INSERT INTO user_roles (user_id, role_code, granted_at) VALUES (?, 'SUPPORT', now())", userId);

        assertProblem(
                api.post("/api/v1/auth/login", Map.of("phone", phone, "password", AuthApiTestSupport.STRONG_PASSWORD)),
                401,
                "INVALID_CREDENTIALS");
    }

    // --- Rotation, réutilisation, déconnexion --------------------------------------------------

    @Test
    void refreshRotatesTokensAndReuseRevokesTheWholeSession() {
        JsonNode first = api.register(AuthApiTestSupport.randomPhone());
        String firstRefresh = first.get("refreshToken").asString();

        MvcTestResult rotated = api.post("/api/v1/auth/refresh", Map.of("refreshToken", firstRefresh));
        assertThat(rotated).hasStatusOk();
        JsonNode second = api.body(rotated);
        assertThat(second.get("refreshToken").asString()).isNotEqualTo(firstRefresh);
        assertThat(second.get("sessionId").asString())
                .isEqualTo(first.get("sessionId").asString());

        // Le premier jeton revient (volé ?) : toute la session tombe, y compris le jeton légitime.
        assertProblem(
                api.post("/api/v1/auth/refresh", Map.of("refreshToken", firstRefresh)), 401, "REFRESH_TOKEN_REUSED");
        assertProblem(
                api.post(
                        "/api/v1/auth/refresh",
                        Map.of("refreshToken", second.get("refreshToken").asString())),
                401,
                "INVALID_REFRESH_TOKEN");
        UUID sessionId = UUID.fromString(first.get("sessionId").asString());
        assertThat(jdbc.queryForObject("SELECT revoke_reason FROM user_sessions WHERE id = ?", String.class, sessionId))
                .isEqualTo("TOKEN_REUSE");
        assertThat(auditActions(UUID.fromString(first.get("userId").asString())))
                .endsWith("REFRESH_TOKEN_REUSED");
    }

    @Test
    void unknownOrExpiredRefreshTokenIsRejected() {
        JsonNode tokens = api.register(AuthApiTestSupport.randomPhone());
        jdbc.update(
                "UPDATE refresh_tokens SET expires_at = now() - interval '1 second' WHERE session_id = ?",
                UUID.fromString(tokens.get("sessionId").asString()));

        assertProblem(
                api.post(
                        "/api/v1/auth/refresh",
                        Map.of("refreshToken", tokens.get("refreshToken").asString())),
                401,
                "INVALID_REFRESH_TOKEN");
        assertProblem(
                api.post("/api/v1/auth/refresh", Map.of("refreshToken", "inconnu")), 401, "INVALID_REFRESH_TOKEN");
    }

    @Test
    void refreshOfASuspendedAccountRevokesTheSession() {
        String phone = AuthApiTestSupport.randomPhone();
        JsonNode tokens = api.register(phone);
        UUID userId = UUID.fromString(tokens.get("userId").asString());
        jdbc.update("UPDATE users SET account_status = 'SUSPENDED' WHERE id = ?", userId);

        assertProblem(
                api.post(
                        "/api/v1/auth/refresh",
                        Map.of("refreshToken", tokens.get("refreshToken").asString())),
                403,
                "ACCOUNT_SUSPENDED");
        assertThat(jdbc.queryForObject(
                        "SELECT revoke_reason FROM user_sessions WHERE id = ?",
                        String.class,
                        UUID.fromString(tokens.get("sessionId").asString())))
                .isEqualTo("ACCOUNT_SUSPENDED");
    }

    @Test
    void logoutRevokesTheCurrentSessionOnly() {
        String phone = AuthApiTestSupport.randomPhone();
        JsonNode phoneSession = api.register(phone);
        JsonNode otherDevice = api.login(phone, AuthApiTestSupport.STRONG_PASSWORD);

        assertThat(api.post(
                        "/api/v1/auth/logout",
                        Map.of(),
                        phoneSession.get("accessToken").asString()))
                .hasStatus(204);

        assertProblem(
                api.post(
                        "/api/v1/auth/refresh",
                        Map.of("refreshToken", phoneSession.get("refreshToken").asString())),
                401,
                "INVALID_REFRESH_TOKEN");
        assertThat(api.post(
                        "/api/v1/auth/refresh",
                        Map.of("refreshToken", otherDevice.get("refreshToken").asString())))
                .hasStatusOk();
        assertThat(auditActions(UUID.fromString(phoneSession.get("userId").asString())))
                .contains("LOGOUT");
    }

    @Test
    void logoutRequiresAuthentication() {
        assertProblem(api.post("/api/v1/auth/logout", Map.of()), 401, "UNAUTHENTICATED");
    }
}
