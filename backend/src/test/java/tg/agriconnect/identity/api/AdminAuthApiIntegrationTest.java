package tg.agriconnect.identity.api;

import static org.assertj.core.api.Assertions.assertThat;
import static tg.agriconnect.identity.api.AdminAuthTestSupport.ADMIN_PASSWORD;
import static tg.agriconnect.identity.api.AdminAuthTestSupport.BASE;
import static tg.agriconnect.identity.api.AdminAuthTestSupport.NEW_ADMIN_PASSWORD;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tg.agriconnect.IntegrationTest;
import tg.agriconnect.RecordingSmsSender;
import tg.agriconnect.identity.api.AdminAuthTestSupport.AdminSession;
import tg.agriconnect.identity.domain.RoleCode;
import tg.agriconnect.identity.domain.User;
import tg.agriconnect.identity.infrastructure.UserCredentialRepository;
import tg.agriconnect.identity.infrastructure.UserRepository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Connexion au back-office : mot de passe, mot de passe temporaire, MFA TOTP, jetons (ADR 0005). */
@IntegrationTest
class AdminAuthApiIntegrationTest {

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

    @Autowired
    UserRepository users;

    @Autowired
    UserCredentialRepository credentials;

    @Autowired
    PasswordEncoder passwordEncoder;

    AuthApiTestSupport api;
    AdminAuthTestSupport admin;

    @BeforeEach
    void setUp() {
        api = new AuthApiTestSupport(mvc, json, sms);
        admin = new AdminAuthTestSupport(api, users, credentials, passwordEncoder);
    }

    private static void assertProblem(MvcTestResult result, int status, String code) {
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

    private MvcTestResult verify(String challenge, String code) {
        return api.post(BASE + "/mfa/verify", Map.of("challengeToken", challenge, "code", code));
    }

    // --- Première connexion : enrôlement ---------------------------------------------------------

    @Test
    void firstLoginEnrollsTheMfaAndOpensAnAdminSession() {
        User user = admin.createInternal(RoleCode.SUPER_ADMIN, false);
        String challenge = admin.challenge(user.getPhoneE164(), "ENROLL_MFA");
        String secret = admin.startEnrollment(challenge);

        // Confirmation sans enrôlement commencé, puis code faux : refusés.
        MvcTestResult wrong = api.post(
                BASE + "/mfa/enrollment/confirm",
                Map.of("challengeToken", challenge, "code", AdminAuthTestSupport.wrongTotp(secret)));
        assertProblem(wrong, 401, "MFA_CODE_INVALID");
        assertThat(wrong).bodyJson().extractingPath("$.remainingAttempts").isEqualTo(4);

        MvcTestResult confirmed = api.post(
                BASE + "/mfa/enrollment/confirm",
                Map.of("challengeToken", challenge, "code", AdminAuthTestSupport.totp(secret, 0)));

        assertThat(confirmed).hasStatusOk();
        JsonNode body = api.body(confirmed);
        assertThat(body.get("backupCodes").values()).hasSize(10);
        var jwt = jwtDecoder.decode(body.get("tokens").get("accessToken").asString());
        assertThat(jwt.getAudience()).containsExactly("agriconnect-admin");
        assertThat(jwt.getExpiresAt()).isBefore(jwt.getIssuedAt().plusSeconds(601));
        UUID sessionId = UUID.fromString(body.get("tokens").get("sessionId").asString());
        assertThat(jdbc.queryForObject("SELECT session_type FROM user_sessions WHERE id = ?", String.class, sessionId))
                .isEqualTo("ADMIN");
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM admin_backup_codes WHERE user_id = ?", Integer.class, user.getId()))
                .isEqualTo(10);
        // Le secret n'est jamais stocké en clair.
        byte[] stored = jdbc.queryForObject(
                "SELECT secret_ciphertext FROM admin_mfa WHERE user_id = ?", byte[].class, user.getId());
        assertThat(new String(stored, java.nio.charset.StandardCharsets.ISO_8859_1))
                .doesNotContain(secret);
        assertThat(auditActions(user.getId()))
                .contains("ADMIN_MFA_FAILED", "ADMIN_MFA_ENROLLED", "ADMIN_LOGIN_SUCCEEDED");
        // Le défi a servi : il ne peut pas être rejoué.
        assertProblem(
                api.post(
                        BASE + "/mfa/enrollment/confirm",
                        Map.of("challengeToken", challenge, "code", AdminAuthTestSupport.totp(secret, 1))),
                401,
                "ADMIN_CHALLENGE_INVALID");
    }

    @Test
    void confirmationRequiresAStartedEnrollment() {
        User user = admin.createInternal(RoleCode.ADMIN, false);
        String challenge = admin.challenge(user.getPhoneE164(), "ENROLL_MFA");

        assertProblem(
                api.post(BASE + "/mfa/enrollment/confirm", Map.of("challengeToken", challenge, "code", "123456")),
                401,
                "ADMIN_CHALLENGE_INVALID");
    }

    // --- Connexions suivantes : vérification -----------------------------------------------------

    @Test
    void laterLoginsVerifyTheTotpWithoutReplay() {
        AdminSession session = admin.enrolledSession(RoleCode.ADMIN);
        String challenge = admin.challenge(session.phone(), "VERIFY_MFA");

        // Le code de l'enrôlement ne resert pas (anti-rejeu).
        assertProblem(verify(challenge, session.enrollmentCode()), 401, "MFA_CODE_INVALID");
        MvcTestResult verified = verify(challenge, AdminAuthTestSupport.totp(session.totpSecret(), 1));

        assertThat(verified).hasStatusOk();
        assertThat(jwtDecoder
                        .decode(api.body(verified).get("accessToken").asString())
                        .getClaimAsStringList("roles"))
                .containsExactly("ADMIN");
    }

    @Test
    void backupCodeWorksOnce() {
        User user = admin.createInternal(RoleCode.SUPPORT, false);
        String challenge = admin.challenge(user.getPhoneE164(), "ENROLL_MFA");
        String secret = admin.startEnrollment(challenge);
        List<String> codes = api
                .body(api.post(
                        BASE + "/mfa/enrollment/confirm",
                        Map.of("challengeToken", challenge, "code", AdminAuthTestSupport.totp(secret, 0))))
                .get("backupCodes")
                .values()
                .stream()
                .map(JsonNode::asString)
                .toList();

        String first = admin.challenge(user.getPhoneE164(), "VERIFY_MFA");
        assertThat(verify(first, codes.get(3).toLowerCase())).hasStatusOk();
        String second = admin.challenge(user.getPhoneE164(), "VERIFY_MFA");
        assertProblem(verify(second, codes.get(3)), 401, "MFA_CODE_INVALID");
        assertThat(auditActions(user.getId())).contains("ADMIN_BACKUP_CODE_USED");
    }

    @Test
    void tooManyWrongCodesCancelTheChallenge() {
        AdminSession session = admin.enrolledSession(RoleCode.MODERATOR);
        String challenge = admin.challenge(session.phone(), "VERIFY_MFA");

        for (int i = 0; i < 4; i++) {
            assertProblem(
                    verify(challenge, AdminAuthTestSupport.wrongTotp(session.totpSecret())), 401, "MFA_CODE_INVALID");
        }
        MvcTestResult last = verify(challenge, AdminAuthTestSupport.wrongTotp(session.totpSecret()));
        assertThat(last).bodyJson().extractingPath("$.remainingAttempts").isEqualTo(0);

        assertProblem(
                verify(challenge, AdminAuthTestSupport.totp(session.totpSecret(), 1)), 401, "ADMIN_CHALLENGE_INVALID");
    }

    // --- Mot de passe temporaire -------------------------------------------------------------

    @Test
    void temporaryPasswordMustBeReplacedBeforeTheMfa() {
        User user = admin.createInternal(RoleCode.SUPPORT, true);
        String challenge = admin.challenge(user.getPhoneE164(), "CHANGE_PASSWORD");

        assertProblem(
                api.post(BASE + "/mfa/enrollment", Map.of("challengeToken", challenge)),
                401,
                "ADMIN_CHALLENGE_INVALID");
        assertProblem(
                api.post(BASE + "/password", Map.of("challengeToken", challenge, "newPassword", ADMIN_PASSWORD)),
                400,
                "PASSWORD_UNCHANGED");
        assertProblem(
                api.post(BASE + "/password", Map.of("challengeToken", challenge, "newPassword", "password")),
                400,
                "PASSWORD_TOO_WEAK");

        MvcTestResult changed =
                api.post(BASE + "/password", Map.of("challengeToken", challenge, "newPassword", NEW_ADMIN_PASSWORD));

        assertThat(changed)
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.nextStep")
                .isEqualTo("ENROLL_MFA");
        assertThat(credentials.findByUserId(user.getId()).orElseThrow().isMustChangePassword())
                .isFalse();
        assertProblem(
                api.post(BASE + "/password", Map.of("challengeToken", challenge, "newPassword", "autre-mot-de-2028")),
                401,
                "ADMIN_CHALLENGE_INVALID");
        assertThat(admin.login(user.getPhoneE164(), NEW_ADMIN_PASSWORD)).hasStatusOk();
        assertThat(auditActions(user.getId())).contains("ADMIN_TEMPORARY_PASSWORD_REPLACED");
    }

    // --- Refus ----------------------------------------------------------------------------------

    @Test
    void onlyActiveInternalAccountsCanStartAnAdminLogin() {
        String userPhone = AuthApiTestSupport.randomPhone();
        api.register(userPhone);
        assertProblem(admin.login(userPhone, AuthApiTestSupport.STRONG_PASSWORD), 401, "INVALID_CREDENTIALS");
        assertProblem(admin.login(AuthApiTestSupport.randomPhone(), ADMIN_PASSWORD), 401, "INVALID_CREDENTIALS");

        User suspended = admin.createInternal(RoleCode.ADMIN, false);
        assertProblem(admin.login(suspended.getPhoneE164(), "mauvais-mot-de-passe"), 401, "INVALID_CREDENTIALS");
        admin.suspend(suspended);
        assertProblem(admin.login(suspended.getPhoneE164(), ADMIN_PASSWORD), 403, "ACCOUNT_SUSPENDED");
    }

    @Test
    void suspensionDuringTheLoginCancelsTheChallenge() {
        User user = admin.createInternal(RoleCode.ADMIN, false);
        String challenge = admin.challenge(user.getPhoneE164(), "ENROLL_MFA");
        admin.suspend(user);

        assertProblem(
                api.post(BASE + "/mfa/enrollment", Map.of("challengeToken", challenge)),
                401,
                "ADMIN_CHALLENGE_INVALID");
        assertProblem(
                api.post(BASE + "/mfa/enrollment", Map.of("challengeToken", "inconnu")),
                401,
                "ADMIN_CHALLENGE_INVALID");
    }

    // --- Jetons et sessions -----------------------------------------------------------------

    @Test
    void adminAndUserTokensAreNotInterchangeable() {
        AdminSession session = admin.enrolledSession(RoleCode.SUPER_ADMIN);
        JsonNode user = api.register(AuthApiTestSupport.randomPhone());

        // Jeton admin sur l'API utilisateur, jeton utilisateur sur l'API admin : 403.
        assertProblem(api.call(HttpMethod.GET, "/api/v1/me", null, session.accessToken()), 403, "ACCESS_DENIED");
        assertProblem(
                api.call(
                        HttpMethod.POST,
                        BASE + "/logout",
                        Map.of(),
                        user.get("accessToken").asString()),
                403,
                "ACCESS_DENIED");
        // Refresh token d'un type de session sur l'autre endpoint : refusé sans être consommé.
        assertProblem(
                api.post("/api/v1/auth/refresh", Map.of("refreshToken", session.refreshToken())),
                401,
                "INVALID_REFRESH_TOKEN");
        assertProblem(
                api.post(
                        BASE + "/refresh",
                        Map.of("refreshToken", user.get("refreshToken").asString())),
                401,
                "INVALID_REFRESH_TOKEN");

        MvcTestResult refreshed = api.post(BASE + "/refresh", Map.of("refreshToken", session.refreshToken()));
        assertThat(refreshed).hasStatusOk();
        assertThat(jwtDecoder
                        .decode(api.body(refreshed).get("accessToken").asString())
                        .getAudience())
                .containsExactly("agriconnect-admin");
    }

    @Test
    void adminSessionsExpireAfterInactivityOrTheirAbsoluteLifetime() {
        AdminSession idle = admin.enrolledSession(RoleCode.ADMIN);
        jdbc.update(
                "UPDATE user_sessions SET last_used_at = now() - interval '31 minutes' WHERE id = ?",
                UUID.fromString(idle.tokens().get("sessionId").asString()));
        assertProblem(
                api.post(BASE + "/refresh", Map.of("refreshToken", idle.refreshToken())), 401, "INVALID_REFRESH_TOKEN");

        AdminSession old = admin.enrolledSession(RoleCode.ADMIN);
        jdbc.update(
                "UPDATE user_sessions SET absolute_expires_at = now() - interval '1 second' WHERE id = ?",
                UUID.fromString(old.tokens().get("sessionId").asString()));
        assertProblem(
                api.post(BASE + "/refresh", Map.of("refreshToken", old.refreshToken())), 401, "INVALID_REFRESH_TOKEN");
    }

    @Test
    void logoutRevokesTheAdminSession() {
        AdminSession session = admin.enrolledSession(RoleCode.SUPPORT);

        assertThat(api.call(HttpMethod.POST, BASE + "/logout", Map.of(), session.accessToken()))
                .hasStatus(204);
        assertProblem(
                api.post(BASE + "/refresh", Map.of("refreshToken", session.refreshToken())),
                401,
                "INVALID_REFRESH_TOKEN");
        assertProblem(api.call(HttpMethod.POST, BASE + "/logout", Map.of(), null), 401, "UNAUTHENTICATED");
    }
}
