package tg.agriconnect.admin.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tg.agriconnect.IntegrationTest;
import tg.agriconnect.identity.domain.RoleCode;
import tg.agriconnect.identity.domain.User;
import tg.agriconnect.identity.infrastructure.UserRepository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Journal d'audit ({@code audit:read}) et tableau de bord ({@code dashboard:read}). */
@IntegrationTest
class AdminAuditAndDashboardIntegrationTest {

    private static final String AUDIT = "/api/v1/admin/audit-logs";
    private static final String STATS = "/api/v1/admin/dashboard/stats";

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JsonMapper json;

    @Autowired
    JwtEncoder jwtEncoder;

    @Autowired
    UserRepository users;

    AdminApiTestSupport api;

    @BeforeEach
    void setUp() {
        api = new AdminApiTestSupport(mvc, json, jwtEncoder, users);
    }

    private static void assertProblem(MvcTestResult result, int status, String code) {
        assertThat(result).hasStatus(status).bodyJson().extractingPath("$.code").isEqualTo(code);
    }

    @Test
    void auditLogIsReadableByAdminsOnly() {
        User user = api.newUser("Kossi", RoleCode.PRODUCER);
        for (RoleCode role : List.of(RoleCode.SUPER_ADMIN, RoleCode.ADMIN)) {
            assertThat(api.get(AUDIT, api.adminToken(role))).as(role.name()).hasStatusOk();
        }
        for (RoleCode role : List.of(RoleCode.MODERATOR, RoleCode.SUPPORT)) {
            assertProblem(api.get(AUDIT, api.adminToken(role)), 403, "ACCESS_DENIED");
        }
        assertProblem(api.get(AUDIT, api.userToken(user)), 403, "ACCESS_DENIED");
        assertProblem(api.get(AUDIT, null), 401, "UNAUTHENTICATED");
    }

    @Test
    void auditLogFiltersAndNamesTheActor() {
        User moderator = api.newInternal(RoleCode.MODERATOR);
        User user = api.newUser("Kossi", RoleCode.PRODUCER);
        assertThat(api.call(
                        HttpMethod.POST,
                        "/api/v1/admin/users/" + user.getId() + "/suspension",
                        Map.of("reason", "Fraude avérée"),
                        api.adminToken(moderator)))
                .hasStatusOk();
        String token = api.adminToken(RoleCode.ADMIN);

        JsonNode page = api.body(
                api.get(AUDIT + "?targetType=USER&targetId=" + user.getId() + "&action=USER_SUSPENDED", token));

        assertThat(page.get("totalElements").asInt()).isEqualTo(1);
        JsonNode entry = page.get("items").get(0);
        assertThat(entry.get("actorId").asString()).isEqualTo(moderator.getId().toString());
        assertThat(entry.get("actorName").asString()).isEqualTo(moderator.getDisplayName());
        assertThat(entry.get("after").get("reason").asString()).isEqualTo("Fraude avérée");
        assertThat(entry.get("before").get("accountStatus").asString()).isEqualTo("ACTIVE");

        JsonNode byActor = api.body(api.get(AUDIT + "?actorId=" + moderator.getId(), token));
        assertThat(byActor.get("items").values())
                .extracting(n -> n.get("action").asString())
                .containsExactly("USER_SUSPENDED");
        JsonNode future =
                api.body(api.get(AUDIT + "?actorId=" + moderator.getId() + "&from=2999-01-01T00:00:00Z", token));
        assertThat(future.get("totalElements").asInt()).isZero();
    }

    @Test
    void auditLogValidatesItsFilters() {
        String token = api.adminToken(RoleCode.ADMIN);
        assertProblem(
                api.get(AUDIT + "?from=2026-12-02T00:00:00Z&to=2026-12-01T00:00:00Z", token), 400, "VALIDATION_FAILED");
        assertProblem(api.get(AUDIT + "?action=drop%20table", token), 400, "VALIDATION_FAILED");
        assertProblem(api.get(AUDIT + "?actorId=pas-un-uuid", token), 400, "MALFORMED_REQUEST");
        assertProblem(api.get(AUDIT + "?size=500", token), 400, "VALIDATION_FAILED");
    }

    @Test
    void dashboardCountsUsersByRoleAndStatusForEveryInternalRole() {
        String token = api.adminToken(RoleCode.SUPPORT);
        JsonNode before = api.body(api.get(STATS, token));
        api.newUser("Kossi", RoleCode.PRODUCER, RoleCode.BUYER);
        api.newInternal(RoleCode.ADMIN);

        JsonNode after = api.body(api.get(STATS, token));

        assertThat(after.get("totalUsers").asLong())
                .isEqualTo(before.get("totalUsers").asLong() + 1);
        assertThat(count(after, "byRole", "role", "PRODUCER"))
                .isEqualTo(count(before, "byRole", "role", "PRODUCER") + 1);
        assertThat(count(after, "byRole", "role", "BUYER")).isEqualTo(count(before, "byRole", "role", "BUYER") + 1);
        assertThat(after.get("byRole").values())
                .extracting(n -> n.get("role").asString())
                .containsExactly(
                        "PRODUCER",
                        "BUYER",
                        "SUPPLIER",
                        "TRANSPORTER",
                        "COOPERATIVE_MANAGER",
                        "EXPERT",
                        "FINANCIAL_PARTNER");
        assertThat(after.get("byStatus").values())
                .extracting(n -> n.get("status").asString())
                .containsExactly("ACTIVE", "SUSPENDED", "DELETED");
        assertThat(after.get("regionAvailable").asBoolean()).isFalse();

        for (RoleCode role : AdminApiTestSupport.INTERNAL_ROLES) {
            assertThat(api.get(STATS, api.adminToken(role))).as(role.name()).hasStatusOk();
        }
        assertProblem(api.get(STATS, api.userToken(api.newUser("Ama", RoleCode.BUYER))), 403, "ACCESS_DENIED");
        assertProblem(api.get(STATS, null), 401, "UNAUTHENTICATED");
    }

    @Test
    void meReturnsTheAdminRolesAndPermissions() {
        User moderator = api.newInternal(RoleCode.MODERATOR);

        JsonNode me = api.body(api.get("/api/v1/admin/me", api.adminToken(moderator)));

        assertThat(me.get("displayName").asString()).isEqualTo(moderator.getDisplayName());
        assertThat(me.get("roles").values()).extracting(JsonNode::asString).containsExactly("MODERATOR");
        assertThat(me.get("permissions").values())
                .extracting(JsonNode::asString)
                .containsExactly("dashboard:read", "report:review", "user:read", "user:suspend", "verification:review");
        assertProblem(
                api.get("/api/v1/admin/me", api.userToken(api.newUser("Ama", RoleCode.BUYER))), 403, "ACCESS_DENIED");
    }

    private static long count(JsonNode stats, String list, String key, String value) {
        for (JsonNode node : stats.get(list).values()) {
            if (node.get(key).asString().equals(value)) {
                return node.get("count").asLong();
            }
        }
        throw new AssertionError(value + " absent");
    }
}
