package tg.agriconnect.admin.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tg.agriconnect.IntegrationTest;
import tg.agriconnect.identity.domain.RoleCode;
import tg.agriconnect.identity.domain.User;
import tg.agriconnect.identity.infrastructure.UserRepository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Gestion des utilisateurs par le back-office : autorisations, règles, audit. */
@IntegrationTest
class AdminUserApiIntegrationTest {

    private static final String USERS = "/api/v1/admin/users";
    private static final Map<String, String> REASON = Map.of("reason", "Annonces frauduleuses signalées");

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JsonMapper json;

    @Autowired
    JwtEncoder jwtEncoder;

    @Autowired
    UserRepository users;

    @Autowired
    JdbcTemplate jdbc;

    AdminApiTestSupport api;

    @BeforeEach
    void setUp() {
        api = new AdminApiTestSupport(mvc, json, jwtEncoder, users);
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

    // --- Autorisations ----------------------------------------------------------------------

    /** Endpoint, méthode, corps, et rôles internes autorisés (docs/security.md). */
    static java.util.stream.Stream<Arguments> endpoints() {
        return java.util.stream.Stream.of(
                Arguments.of(HttpMethod.GET, "", null, "SUPER_ADMIN,ADMIN,MODERATOR,SUPPORT"),
                Arguments.of(HttpMethod.GET, "/{id}", null, "SUPER_ADMIN,ADMIN,MODERATOR,SUPPORT"),
                Arguments.of(HttpMethod.POST, "/{id}/suspension", REASON, "SUPER_ADMIN,ADMIN,MODERATOR"),
                Arguments.of(HttpMethod.POST, "/{id}/reactivation", REASON, "SUPER_ADMIN,ADMIN,MODERATOR"),
                Arguments.of(HttpMethod.PUT, "/{id}/roles/EXPERT", null, "SUPER_ADMIN,ADMIN"),
                Arguments.of(HttpMethod.DELETE, "/{id}/roles/BUYER", null, "SUPER_ADMIN,ADMIN"));
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("endpoints")
    void eachEndpointRequiresItsPermission(HttpMethod method, String path, Map<String, ?> body, String allowed) {
        for (RoleCode role : AdminApiTestSupport.INTERNAL_ROLES) {
            User target = api.newUser("Cible", RoleCode.PRODUCER, RoleCode.BUYER);
            if (path.endsWith("reactivation")) {
                // Réactivation : il faut un compte suspendu.
                api.call(
                        HttpMethod.POST,
                        USERS + "/" + target.getId() + "/suspension",
                        REASON,
                        api.adminToken(RoleCode.SUPER_ADMIN));
            }
            MvcTestResult result = api.call(
                    method, USERS + path.replace("{id}", target.getId().toString()), body, api.adminToken(role));
            if (allowed.contains(role.name())) {
                assertThat(result).as(role + " " + method + " " + path).hasStatusOk();
            } else {
                assertThat(result).as(role + " " + method + " " + path).hasStatus(403);
            }
        }
        User target = api.newUser("Cible", RoleCode.PRODUCER);
        String uri = USERS + path.replace("{id}", target.getId().toString());
        assertProblem(api.call(method, uri, body, null), 401, "UNAUTHENTICATED");
        // Même un jeton utilisateur portant un rôle interne n'ouvre pas le back-office.
        assertProblem(api.call(method, uri, body, api.userToken(target)), 403, "ACCESS_DENIED");
    }

    // --- Liste et recherche -----------------------------------------------------------------

    private static String randomLetters(int length) {
        StringBuilder letters = new StringBuilder();
        java.util.concurrent.ThreadLocalRandom random = java.util.concurrent.ThreadLocalRandom.current();
        for (int i = 0; i < length; i++) {
            letters.append((char) ('a' + random.nextInt(26)));
        }
        return letters.toString();
    }

    @Test
    void listMasksPhonesFiltersAndExcludesInternalAccounts() {
        // Lettres seulement : des chiffres dans q sont aussi cherchés dans les numéros (faux positifs).
        String marker = "Zorrovski" + randomLetters(6);
        User producer = api.newUser(marker + " Kossi", RoleCode.PRODUCER);
        User buyer = api.newUser(marker + " Ama", RoleCode.BUYER);
        api.newInternal(RoleCode.SUPPORT);
        String token = api.adminToken(RoleCode.SUPPORT);

        JsonNode page = api.body(api.get(USERS + "?q=" + marker.toLowerCase() + "&sort=displayName", token));
        assertThat(page.get("totalElements").asInt()).isEqualTo(2);
        assertThat(page.get("items").get(0).get("displayName").asString()).isEqualTo(marker + " Ama");
        String masked = page.get("items").get(0).get("maskedPhone").asString();
        assertThat(masked).contains("••").doesNotContain(buyer.getPhoneE164().substring(6, 10));
        assertThat(page.get("items").get(0).has("phone")).isFalse();

        JsonNode byRole = api.body(api.get(USERS + "?q=" + marker + "&role=PRODUCER", token));
        assertThat(byRole.get("items").values())
                .extracting(n -> n.get("id").asString())
                .containsExactly(producer.getId().toString());

        String digits = producer.getPhoneE164().substring(5);
        JsonNode byPhone = api.body(api.get(USERS + "?q=" + digits, token));
        assertThat(byPhone.get("items").values())
                .extracting(n -> n.get("id").asString())
                .contains(producer.getId().toString());

        JsonNode internal = api.body(api.get(USERS + "?role=SUPPORT", token));
        assertThat(internal.get("totalElements").asInt()).isZero();
    }

    @Test
    void searchValidatesPaginationAndSort() {
        String token = api.adminToken(RoleCode.SUPPORT);
        assertProblem(api.get(USERS + "?size=101", token), 400, "VALIDATION_FAILED");
        assertProblem(api.get(USERS + "?sort=phone_e164", token), 400, "VALIDATION_FAILED");
        assertProblem(api.get(USERS + "?sort=passwordHash", token), 400, "VALIDATION_FAILED");
        assertThat(api.get(USERS + "?q=%25_%5C", token)).hasStatusOk();
    }

    @Test
    void likeWildcardsInTheQueryAreLiteral() {
        String token = api.adminToken(RoleCode.SUPPORT);
        // « _ » est un joker de LIKE : échappé, il ne correspond qu'à lui-même.
        api.newUser("Ama", RoleCode.PRODUCER);
        JsonNode page = api.body(api.get(USERS + "?q=_", token));
        assertThat(page.get("totalElements").asInt()).isZero();
    }

    @Test
    void detailShowsTheFullPhoneAndInternalAccountsAreNotFound() {
        User user = api.newUser("Afi", RoleCode.PRODUCER);
        String token = api.adminToken(RoleCode.SUPPORT);

        MvcTestResult detail = api.get(USERS + "/" + user.getId(), token);
        assertThat(detail).hasStatusOk().bodyJson().extractingPath("$.phone").isEqualTo(user.getPhoneE164());

        User internal = api.newInternal(RoleCode.ADMIN);
        assertProblem(api.get(USERS + "/" + internal.getId(), token), 404, "USER_NOT_FOUND");
        assertProblem(api.get(USERS + "/" + UUID.randomUUID(), token), 404, "USER_NOT_FOUND");
    }

    // --- Suspension -------------------------------------------------------------------------

    @Test
    void suspensionRequiresAReasonRevokesSessionsAndIsAudited() {
        User user = api.newUser("Kodjo", RoleCode.PRODUCER);
        User moderator = api.newInternal(RoleCode.MODERATOR);
        String token = api.adminToken(moderator);
        jdbc.update(
                "INSERT INTO user_sessions (id, user_id, session_type, last_used_at, created_at, updated_at, version)"
                        + " VALUES (?, ?, 'USER', now(), now(), now(), 0)",
                UUID.randomUUID(),
                user.getId());

        assertProblem(
                api.call(HttpMethod.POST, USERS + "/" + user.getId() + "/suspension", Map.of("reason", " "), token),
                400,
                "VALIDATION_FAILED");
        MvcTestResult suspended = api.call(HttpMethod.POST, USERS + "/" + user.getId() + "/suspension", REASON, token);

        assertThat(suspended).hasStatusOk();
        JsonNode body = api.body(suspended);
        assertThat(body.get("accountStatus").asString()).isEqualTo("SUSPENDED");
        assertThat(body.get("activeSessions").asInt()).isZero();
        assertThat(body.get("statusHistory").get(0).get("reason").asString()).isEqualTo(REASON.get("reason"));
        assertThat(body.get("statusHistory").get(0).get("changedBy").asString())
                .isEqualTo(moderator.getId().toString());
        assertThat(body.get("statusHistory").get(0).get("changedByName").asString())
                .isEqualTo(moderator.getDisplayName());
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM user_sessions WHERE user_id = ? AND revoke_reason = 'ACCOUNT_SUSPENDED'",
                        Integer.class,
                        user.getId()))
                .isEqualTo(1);
        assertThat(lastAuditAction(user.getId())).isEqualTo("USER_SUSPENDED");
        assertThat(jdbc.queryForObject(
                        "SELECT actor_id FROM audit_logs WHERE target_id = ? AND action = 'USER_SUSPENDED'",
                        UUID.class,
                        user.getId()))
                .isEqualTo(moderator.getId());

        assertProblem(
                api.call(HttpMethod.POST, USERS + "/" + user.getId() + "/suspension", REASON, token),
                409,
                "ACCOUNT_STATUS_CONFLICT");

        MvcTestResult reactivated = api.call(
                HttpMethod.POST, USERS + "/" + user.getId() + "/reactivation", Map.of("reason", "Erreur"), token);
        assertThat(reactivated)
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.accountStatus")
                .isEqualTo("ACTIVE");
        assertThat(lastAuditAction(user.getId())).isEqualTo("USER_REACTIVATED");
    }

    // --- Rôles ------------------------------------------------------------------------------

    @Test
    void rolesCanBeGrantedAndRevokedButNeverTheLastOneNorAnInternalRole() {
        User user = api.newUser("Yawa", RoleCode.PRODUCER);
        String token = api.adminToken(RoleCode.ADMIN);
        String roles = USERS + "/" + user.getId() + "/roles/";

        MvcTestResult granted = api.call(HttpMethod.PUT, roles + "COOPERATIVE_MANAGER", null, token);
        assertThat(granted).hasStatusOk();
        assertThat(api.body(granted).get("roles").values())
                .extracting(r -> r.get("role").asString())
                .containsExactly("COOPERATIVE_MANAGER", "PRODUCER");
        assertThat(lastAuditAction(user.getId())).isEqualTo("USER_ROLE_GRANTED");
        // Idempotent : pas de second audit.
        assertThat(api.call(HttpMethod.PUT, roles + "COOPERATIVE_MANAGER", null, token))
                .hasStatusOk();
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM audit_logs WHERE target_id = ? AND action = 'USER_ROLE_GRANTED'",
                        Integer.class,
                        user.getId()))
                .isEqualTo(1);

        assertProblem(api.call(HttpMethod.PUT, roles + "SUPER_ADMIN", null, token), 400, "ROLE_NOT_ASSIGNABLE");
        assertProblem(api.call(HttpMethod.PUT, roles + "HACKER", null, token), 400, "MALFORMED_REQUEST");

        assertThat(api.call(HttpMethod.DELETE, roles + "PRODUCER", null, token)).hasStatusOk();
        assertThat(lastAuditAction(user.getId())).isEqualTo("USER_ROLE_REVOKED");
        assertProblem(api.call(HttpMethod.DELETE, roles + "COOPERATIVE_MANAGER", null, token), 409, "LAST_ROLE");
    }
}
