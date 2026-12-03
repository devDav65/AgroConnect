package tg.agriconnect.admin.api;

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
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tg.agriconnect.IntegrationTest;
import tg.agriconnect.identity.domain.AdminMfa;
import tg.agriconnect.identity.domain.RoleCode;
import tg.agriconnect.identity.domain.User;
import tg.agriconnect.identity.infrastructure.AdminMfaRepository;
import tg.agriconnect.identity.infrastructure.UserRepository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Comptes internes : SUPER_ADMIN uniquement, garde-fous (soi-même, dernier SUPER_ADMIN), audit. */
@IntegrationTest
class AdminAccountApiIntegrationTest {

    private static final String ADMINS = "/api/v1/admin/admins";
    private static final Map<String, String> REASON = Map.of("reason", "Départ de l'équipe support");

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JsonMapper json;

    @Autowired
    JwtEncoder jwtEncoder;

    @Autowired
    UserRepository users;

    @Autowired
    AdminMfaRepository mfas;

    @Autowired
    JdbcTemplate jdbc;

    AdminApiTestSupport api;
    User superAdmin;
    String token;

    @BeforeEach
    void setUp() {
        api = new AdminApiTestSupport(mvc, json, jwtEncoder, users);
        superAdmin = api.newInternal(RoleCode.SUPER_ADMIN);
        token = api.adminToken(superAdmin);
    }

    private static void assertProblem(MvcTestResult result, int status, String code) {
        assertThat(result).hasStatus(status).bodyJson().extractingPath("$.code").isEqualTo(code);
    }

    private String lastAuditAction(UUID target) {
        return jdbc.queryForObject(
                "SELECT action FROM audit_logs WHERE target_id = ? ORDER BY occurred_at DESC LIMIT 1",
                String.class,
                target);
    }

    @Test
    void onlySuperAdminsManageInternalAccounts() {
        User target = api.newInternal(RoleCode.SUPPORT);
        List<Object[]> calls = List.of(
                new Object[] {HttpMethod.GET, ADMINS, null},
                new Object[] {HttpMethod.GET, ADMINS + "/" + target.getId(), null},
                new Object[] {
                    HttpMethod.POST,
                    ADMINS,
                    Map.of("phone", AdminApiTestSupport.randomPhone(), "displayName", "X", "role", "SUPPORT")
                },
                new Object[] {HttpMethod.POST, ADMINS + "/" + target.getId() + "/deactivation", REASON},
                new Object[] {HttpMethod.POST, ADMINS + "/" + target.getId() + "/reactivation", REASON},
                new Object[] {HttpMethod.PUT, ADMINS + "/" + target.getId() + "/role", Map.of("role", "MODERATOR")},
                new Object[] {HttpMethod.POST, ADMINS + "/" + target.getId() + "/mfa-reset", null});
        User user = api.newUser("Kossi", RoleCode.PRODUCER);
        for (Object[] call : calls) {
            HttpMethod method = (HttpMethod) call[0];
            String uri = (String) call[1];
            @SuppressWarnings("unchecked")
            Map<String, ?> body = (Map<String, ?>) call[2];
            for (RoleCode role : List.of(RoleCode.ADMIN, RoleCode.MODERATOR, RoleCode.SUPPORT)) {
                assertProblem(api.call(method, uri, body, api.adminToken(role)), 403, "ACCESS_DENIED");
            }
            assertProblem(api.call(method, uri, body, api.userToken(user)), 403, "ACCESS_DENIED");
            assertProblem(api.call(method, uri, body, null), 401, "UNAUTHENTICATED");
        }
        assertThat(api.get(ADMINS + "/" + target.getId(), token)).hasStatusOk();
    }

    @Test
    void createdAdminGetsATemporaryPasswordToChangeAtFirstLogin() {
        String phone = AdminApiTestSupport.randomPhone();

        MvcTestResult created = api.call(
                HttpMethod.POST,
                ADMINS,
                Map.of("phone", phone, "displayName", "Afi Mensah", "role", "MODERATOR"),
                token);

        assertThat(created).hasStatus(201);
        JsonNode body = api.body(created);
        String temporaryPassword = body.get("temporaryPassword").asString();
        assertThat(temporaryPassword).hasSize(16);
        assertThat(body.get("admin").get("roles").get(0).get("role").asString()).isEqualTo("MODERATOR");
        assertThat(body.get("admin").get("roles").get(0).get("grantedBy").asString())
                .isEqualTo(superAdmin.getId().toString());
        UUID id = UUID.fromString(body.get("admin").get("id").asString());
        assertThat(lastAuditAction(id)).isEqualTo("ADMIN_ACCOUNT_CREATED");
        assertThat(jdbc.queryForObject(
                        "SELECT after_state::text FROM audit_logs WHERE target_id = ?", String.class, id))
                .doesNotContain(temporaryPassword)
                .doesNotContain(phone);

        MvcTestResult login = api.call(
                HttpMethod.POST,
                "/api/v1/admin/auth/login",
                Map.of("phone", phone, "password", temporaryPassword),
                null);
        assertThat(login).hasStatusOk().bodyJson().extractingPath("$.nextStep").isEqualTo("CHANGE_PASSWORD");

        assertProblem(
                api.call(
                        HttpMethod.POST,
                        ADMINS,
                        Map.of("phone", phone, "displayName", "Bis", "role", "SUPPORT"),
                        token),
                409,
                "PHONE_ALREADY_USED");
        assertProblem(
                api.call(
                        HttpMethod.POST,
                        ADMINS,
                        Map.of("phone", AdminApiTestSupport.randomPhone(), "displayName", "X", "role", "PRODUCER"),
                        token),
                400,
                "ROLE_NOT_ASSIGNABLE");
    }

    @Test
    void listShowsOnlyInternalAccountsWithMaskedPhones() {
        User support = api.newInternal(RoleCode.SUPPORT);
        api.newUser("Équipe SUPPORT", RoleCode.PRODUCER);

        JsonNode page = api.body(api.get(ADMINS + "?q=" + support.getPhoneE164().substring(4), token));

        assertThat(page.get("items").values()).hasSize(1);
        assertThat(page.get("items").get(0).get("maskedPhone").asString()).contains("••");
        assertProblem(api.get("/api/v1/admin/users/" + support.getId(), token), 404, "USER_NOT_FOUND");
        assertProblem(api.get(ADMINS + "/" + api.newUser("Ama", RoleCode.BUYER).getId(), token), 404, "USER_NOT_FOUND");
    }

    @Test
    void adminsCannotTargetThemselves() {
        assertProblem(
                api.call(HttpMethod.POST, ADMINS + "/" + superAdmin.getId() + "/deactivation", REASON, token),
                403,
                "CANNOT_TARGET_SELF");
        assertProblem(
                api.call(HttpMethod.PUT, ADMINS + "/" + superAdmin.getId() + "/role", Map.of("role", "ADMIN"), token),
                403,
                "CANNOT_TARGET_SELF");
        assertProblem(
                api.call(HttpMethod.POST, ADMINS + "/" + superAdmin.getId() + "/mfa-reset", null, token),
                403,
                "CANNOT_TARGET_SELF");
    }

    @Test
    void theLastActiveSuperAdminIsNeverRemoved() {
        // Un seul SUPER_ADMIN actif : la cible. L'acteur (jeton signé) est suspendu pour le test.
        User last = api.newInternal(RoleCode.SUPER_ADMIN);
        List<UUID> others = jdbc.queryForList(
                "SELECT u.id FROM users u JOIN user_roles r ON r.user_id = u.id AND r.role_code = 'SUPER_ADMIN'"
                        + " WHERE u.account_status = 'ACTIVE' AND u.id <> ?",
                UUID.class,
                last.getId());
        try {
            others.forEach(id -> jdbc.update("UPDATE users SET account_status = 'SUSPENDED' WHERE id = ?", id));

            assertProblem(
                    api.call(HttpMethod.POST, ADMINS + "/" + last.getId() + "/deactivation", REASON, token),
                    409,
                    "LAST_SUPER_ADMIN");
            assertProblem(
                    api.call(HttpMethod.PUT, ADMINS + "/" + last.getId() + "/role", Map.of("role", "ADMIN"), token),
                    409,
                    "LAST_SUPER_ADMIN");
        } finally {
            others.forEach(id -> jdbc.update("UPDATE users SET account_status = 'ACTIVE' WHERE id = ?", id));
        }
        // Avec un autre SUPER_ADMIN actif, la rétrogradation passe.
        assertThat(api.call(HttpMethod.PUT, ADMINS + "/" + last.getId() + "/role", Map.of("role", "ADMIN"), token))
                .hasStatusOk();
    }

    @Test
    void roleChangeDeactivationAndMfaResetRevokeSessionsAndAreAudited() {
        User admin = api.newInternal(RoleCode.SUPPORT);
        mfas.saveAndFlush(new AdminMfa(admin.getId(), new byte[] {1, 2, 3}, 1, Instant.now()));
        Runnable openSession = () -> jdbc.update(
                "INSERT INTO user_sessions (id, user_id, session_type, last_used_at, created_at, updated_at, version)"
                        + " VALUES (?, ?, 'ADMIN', now(), now(), now(), 0)",
                UUID.randomUUID(),
                admin.getId());
        String uri = ADMINS + "/" + admin.getId();

        openSession.run();
        MvcTestResult changed = api.call(HttpMethod.PUT, uri + "/role", Map.of("role", "MODERATOR"), token);
        assertThat(changed).hasStatusOk();
        assertThat(api.body(changed).get("roles").values())
                .extracting(r -> r.get("role").asString())
                .containsExactly("MODERATOR");
        assertThat(api.body(changed).get("activeSessions").asInt()).isZero();
        assertThat(lastAuditAction(admin.getId())).isEqualTo("ADMIN_ROLE_CHANGED");
        assertProblem(
                api.call(HttpMethod.PUT, uri + "/role", Map.of("role", "EXPERT"), token), 400, "ROLE_NOT_ASSIGNABLE");

        openSession.run();
        MvcTestResult reset = api.call(HttpMethod.POST, uri + "/mfa-reset", null, token);
        assertThat(reset).hasStatusOk();
        assertThat(api.body(reset).get("mfaEnrolled").asBoolean()).isFalse();
        assertThat(api.body(reset).get("activeSessions").asInt()).isZero();
        assertThat(mfas.existsByUserId(admin.getId())).isFalse();
        assertThat(lastAuditAction(admin.getId())).isEqualTo("ADMIN_MFA_RESET");

        openSession.run();
        MvcTestResult deactivated = api.call(HttpMethod.POST, uri + "/deactivation", REASON, token);
        assertThat(deactivated)
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.accountStatus")
                .isEqualTo("SUSPENDED");
        assertThat(api.body(deactivated).get("activeSessions").asInt()).isZero();
        assertThat(lastAuditAction(admin.getId())).isEqualTo("ADMIN_ACCOUNT_DEACTIVATED");

        assertThat(api.call(HttpMethod.POST, uri + "/reactivation", REASON, token))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.accountStatus")
                .isEqualTo("ACTIVE");
        assertThat(lastAuditAction(admin.getId())).isEqualTo("ADMIN_ACCOUNT_REACTIVATED");
    }
}
