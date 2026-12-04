package tg.agriconnect.admin.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tg.agriconnect.IntegrationTest;
import tg.agriconnect.identity.domain.RoleCode;
import tg.agriconnect.identity.infrastructure.UserRepository;
import tools.jackson.databind.json.JsonMapper;

/**
 * Droits du back-office de modération (ADR 0012, décision 7) : chaque endpoint est refusé à chaque
 * rôle interne qui n'a pas la permission, à un jeton utilisateur et sans jeton. Un rôle autorisé
 * passe le contrôle d'accès (liste : 200 ; ressource inexistante : 404).
 */
@IntegrationTest
class ModerationAccessIntegrationTest {

    private static final String REVIEWERS = "SUPER_ADMIN,ADMIN,MODERATOR";
    private static final String SUPPORT_TEAM = "SUPER_ADMIN,ADMIN,SUPPORT";
    private static final Map<String, String> REASON = Map.of("reason", "Contenu frauduleux");
    private static final Map<String, String> CONCLUSION = Map.of("conclusion", "Accord trouvé entre les parties");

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

    /** Méthode, chemin, corps, rôles internes autorisés. */
    static Stream<Arguments> endpoints() {
        return Stream.of(
                Arguments.of(HttpMethod.GET, "/api/v1/admin/verifications", null, REVIEWERS),
                Arguments.of(HttpMethod.GET, "/api/v1/admin/verifications/{id}", null, REVIEWERS),
                Arguments.of(HttpMethod.POST, "/api/v1/admin/verifications/{id}/approval", null, REVIEWERS),
                Arguments.of(HttpMethod.POST, "/api/v1/admin/verifications/{id}/rejection", REASON, REVIEWERS),
                Arguments.of(HttpMethod.GET, "/api/v1/admin/reports", null, REVIEWERS),
                Arguments.of(HttpMethod.GET, "/api/v1/admin/reports/{id}", null, REVIEWERS),
                Arguments.of(HttpMethod.POST, "/api/v1/admin/reports/{id}/dismissal", Map.of(), REVIEWERS),
                Arguments.of(HttpMethod.POST, "/api/v1/admin/reports/{id}/listing-removal", REASON, REVIEWERS),
                Arguments.of(HttpMethod.POST, "/api/v1/admin/reports/{id}/message-hiding", REASON, REVIEWERS),
                // report:review et user:suspend.
                Arguments.of(HttpMethod.POST, "/api/v1/admin/reports/{id}/user-suspension", REASON, REVIEWERS),
                Arguments.of(HttpMethod.GET, "/api/v1/admin/disputes", null, SUPPORT_TEAM),
                Arguments.of(HttpMethod.GET, "/api/v1/admin/disputes/{id}", null, SUPPORT_TEAM),
                Arguments.of(HttpMethod.POST, "/api/v1/admin/disputes/{id}/resolution", CONCLUSION, SUPPORT_TEAM),
                Arguments.of(HttpMethod.POST, "/api/v1/admin/disputes/{id}/rejection", CONCLUSION, SUPPORT_TEAM));
    }

    private static void assertProblem(MvcTestResult result, int status, String code, String description) {
        assertThat(result)
                .as(description)
                .hasStatus(status)
                .bodyJson()
                .extractingPath("$.code")
                .isEqualTo(code);
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("endpoints")
    void eachEndpointRequiresItsPermission(HttpMethod method, String path, Map<String, ?> body, String allowed) {
        String uri = path.replace("{id}", UUID.randomUUID().toString());
        boolean list = !path.contains("{id}");
        for (RoleCode role : AdminApiTestSupport.INTERNAL_ROLES) {
            MvcTestResult result = api.call(method, uri, body, api.adminToken(role));
            String description = role + " " + method + " " + path;
            if (!allowed.contains(role.name())) {
                assertProblem(result, 403, "ACCESS_DENIED", description);
            } else if (list) {
                assertThat(result).as(description).hasStatusOk();
            } else {
                assertThat(result).as(description).hasStatus(404);
            }
        }
        assertProblem(api.call(method, uri, body, null), 401, "UNAUTHENTICATED", "sans jeton");
        // Un jeton de l'application utilisateur n'ouvre pas le back-office.
        assertProblem(
                api.call(method, uri, body, api.userToken(api.newUser("Afi", RoleCode.BUYER))),
                403,
                "ACCESS_DENIED",
                "jeton utilisateur");
    }
}
