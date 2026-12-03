package tg.agriconnect.admin.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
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

/** Gestion des référentiels par le back-office : autorisations, règles, audit. */
@IntegrationTest
class AdminCatalogApiIntegrationTest {

    private static final String BASE = "/api/v1/admin/catalog";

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
    String token;

    @BeforeEach
    void setUp() {
        api = new AdminApiTestSupport(mvc, json, jwtEncoder, users);
        token = api.adminToken(RoleCode.ADMIN);
    }

    private static String code(String prefix) {
        return prefix + "_"
                + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
    }

    private static Map<String, Object> names(String fr) {
        Map<String, Object> names = new HashMap<>();
        names.put("fr", fr);
        return names;
    }

    private static void assertProblem(MvcTestResult result, int status, String code) {
        assertThat(result).hasStatus(status).bodyJson().extractingPath("$.code").isEqualTo(code);
    }

    private JsonNode created(MvcTestResult result) {
        assertThat(result).hasStatus(201);
        return api.body(result);
    }

    private JsonNode newCategory() {
        return created(api.call(
                HttpMethod.POST,
                BASE + "/categories",
                Map.of("code", code("CAT"), "names", names("Épices"), "sortOrder", 50),
                token));
    }

    private JsonNode newProduct(JsonNode category) {
        return created(api.call(
                HttpMethod.POST,
                BASE + "/products",
                Map.of(
                        "categoryId", category.get("id").asString(),
                        "code", code("PRD"),
                        "names", names("Gingembre"),
                        "sortOrder", 1),
                token));
    }

    private JsonNode publicCatalog() {
        return api.body(api.get("/api/v1/catalog", null));
    }

    private static boolean containsCode(JsonNode items, String code) {
        for (JsonNode item : items) {
            if (item.get("code").asString().equals(code)) {
                return true;
            }
        }
        return false;
    }

    // --- Autorisations ----------------------------------------------------------------------

    static Stream<Arguments> endpoints() {
        Map<String, Object> category = Map.of("names", Map.of("fr", "X"), "sortOrder", 1, "version", 0);
        return Stream.of(
                Arguments.of(HttpMethod.GET, "/categories", null),
                Arguments.of(
                        HttpMethod.POST,
                        "/categories",
                        Map.of("code", "X", "names", Map.of("fr", "X"), "sortOrder", 1)),
                Arguments.of(HttpMethod.PUT, "/categories/{id}", category),
                Arguments.of(HttpMethod.POST, "/categories/{id}/activation", null),
                Arguments.of(HttpMethod.POST, "/categories/{id}/deactivation", null),
                Arguments.of(HttpMethod.GET, "/products", null),
                Arguments.of(HttpMethod.POST, "/products/{id}/deactivation", null),
                Arguments.of(HttpMethod.GET, "/units", null),
                // Code inexistant : ce test ne doit modifier aucune donnée partagée (ex. désactiver KG).
                Arguments.of(HttpMethod.POST, "/units/NO_SUCH_UNIT/deactivation", null));
    }

    /** Seuls SUPER_ADMIN et ADMIN ont {@code catalog:manage} ; refus vérifié avant tout traitement. */
    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("endpoints")
    void eachEndpointRequiresCatalogManage(HttpMethod method, String path, Map<String, ?> body) {
        String uri = BASE + path.replace("{id}", UUID.randomUUID().toString());
        for (RoleCode role : AdminApiTestSupport.INTERNAL_ROLES) {
            MvcTestResult result = api.call(method, uri, body, api.adminToken(role));
            if (role == RoleCode.SUPER_ADMIN || role == RoleCode.ADMIN) {
                assertThat(result.getResponse().getStatus())
                        .as(role + " " + method + " " + path)
                        .isNotIn(401, 403);
            } else {
                assertProblem(result, 403, "ACCESS_DENIED");
            }
        }
        assertProblem(api.call(method, uri, body, null), 401, "UNAUTHENTICATED");
        User user = api.newUser("Acheteur", RoleCode.BUYER);
        assertProblem(api.call(method, uri, body, api.userToken(user)), 403, "ACCESS_DENIED");
    }

    // --- Catégories -------------------------------------------------------------------------

    @Test
    void createsUpdatesAndAuditsACategory() {
        JsonNode category = newCategory();
        String id = category.get("id").asString();
        assertThat(category.get("active").asBoolean()).isTrue();
        assertThat(category.get("productCount").asLong()).isZero();
        assertThat(category.get("names").get("fr").asString()).isEqualTo("Épices");

        Map<String, Object> renamed = Map.of(
                "names", Map.of("fr", "  Épices   et condiments ", "ee", " ", "kbp", "Test kbp"),
                "sortOrder", 60,
                "version", category.get("version").asLong());
        JsonNode updated = api.body(api.call(HttpMethod.PUT, BASE + "/categories/" + id, renamed, token));
        assertThat(updated.get("names").get("fr").asString()).isEqualTo("Épices et condiments");
        assertThat(updated.get("names").get("ee").isNull()).isTrue();
        assertThat(updated.get("names").get("kbp").asString()).isEqualTo("Test kbp");
        assertThat(updated.get("code").asString())
                .isEqualTo(category.get("code").asString());

        // Version périmée : quelqu'un a modifié entre-temps.
        assertProblem(api.call(HttpMethod.PUT, BASE + "/categories/" + id, renamed, token), 409, "CONFLICT");

        assertThat(jdbc.queryForList(
                        "SELECT action FROM audit_logs WHERE target_id = ?::uuid ORDER BY occurred_at",
                        String.class,
                        id))
                .containsExactly("CATEGORY_CREATED", "CATEGORY_UPDATED");
        Map<String, Object> audit = jdbc.queryForMap(
                "SELECT actor_id, before_state::text AS before, after_state::text AS after FROM audit_logs"
                        + " WHERE target_id = ?::uuid AND action = 'CATEGORY_UPDATED'",
                id);
        assertThat(audit.get("actor_id")).isNotNull();
        assertThat((String) audit.get("before")).contains("Épices");
        assertThat((String) audit.get("after")).contains("Épices et condiments");
    }

    @Test
    void rejectsDuplicateOrInvalidCodes() {
        assertProblem(
                api.call(
                        HttpMethod.POST,
                        BASE + "/categories",
                        Map.of("code", "CEREALS", "names", names("Doublon"), "sortOrder", 1),
                        token),
                409,
                "CATALOG_CODE_TAKEN");
        assertProblem(
                api.call(
                        HttpMethod.POST,
                        BASE + "/categories",
                        Map.of("code", "épices", "names", names("Minuscules"), "sortOrder", 1),
                        token),
                400,
                "VALIDATION_FAILED");
        assertProblem(
                api.call(
                        HttpMethod.POST,
                        BASE + "/categories",
                        Map.of("code", code("CAT"), "names", names("   "), "sortOrder", 1),
                        token),
                400,
                "VALIDATION_FAILED");
        assertThat(api.call(
                        HttpMethod.POST,
                        BASE + "/categories",
                        Map.of("code", code("CAT"), "names", names("Sans ordre")),
                        token))
                .hasStatus(400)
                .bodyJson()
                .extractingPath("$.code")
                .isEqualTo("VALIDATION_FAILED");
        assertProblem(
                api.call(HttpMethod.POST, BASE + "/categories/" + UUID.randomUUID() + "/activation", null, token),
                404,
                "CATEGORY_NOT_FOUND");
    }

    // --- Produits ---------------------------------------------------------------------------

    @Test
    void deactivatingACategoryHidesItsProductsAndBlocksTheirActivation() {
        JsonNode category = newCategory();
        JsonNode product = newProduct(category);
        String categoryId = category.get("id").asString();
        String productId = product.get("id").asString();
        assertThat(product.get("categoryCode").asString())
                .isEqualTo(category.get("code").asString());
        assertThat(containsCode(
                        publicCatalog().get("categories"), category.get("code").asString()))
                .isTrue();

        api.call(HttpMethod.POST, BASE + "/categories/" + categoryId + "/deactivation", null, token);
        assertThat(containsCode(
                        publicCatalog().get("categories"), category.get("code").asString()))
                .isFalse();

        // Produit toujours actif en base, mais ne peut être réactivé ni créé dans cette catégorie.
        api.call(HttpMethod.POST, BASE + "/products/" + productId + "/deactivation", null, token);
        assertProblem(
                api.call(HttpMethod.POST, BASE + "/products/" + productId + "/activation", null, token),
                409,
                "CATEGORY_INACTIVE");
        assertProblem(
                api.call(
                        HttpMethod.POST,
                        BASE + "/products",
                        Map.of(
                                "categoryId",
                                categoryId,
                                "code",
                                code("PRD"),
                                "names",
                                names("Curcuma"),
                                "sortOrder",
                                2),
                        token),
                409,
                "CATEGORY_INACTIVE");

        api.call(HttpMethod.POST, BASE + "/categories/" + categoryId + "/activation", null, token);
        JsonNode reactivated =
                api.body(api.call(HttpMethod.POST, BASE + "/products/" + productId + "/activation", null, token));
        assertThat(reactivated.get("active").asBoolean()).isTrue();

        JsonNode list = api.body(api.get(BASE + "/products?categoryId=" + categoryId, token));
        assertThat(list.size()).isEqualTo(1);
        JsonNode categories = api.body(api.get(BASE + "/categories", token));
        for (JsonNode c : categories) {
            if (c.get("id").asString().equals(categoryId)) {
                assertThat(c.get("productCount").asLong()).isEqualTo(1);
            }
        }
    }

    @Test
    void movesAProductToAnotherCategory() {
        JsonNode first = newCategory();
        JsonNode second = newCategory();
        JsonNode product = newProduct(first);
        JsonNode moved = api.body(api.call(
                HttpMethod.PUT,
                BASE + "/products/" + product.get("id").asString(),
                Map.of(
                        "categoryId", second.get("id").asString(),
                        "names", names("Gingembre frais"),
                        "sortOrder", 3,
                        "version", product.get("version").asLong()),
                token));
        assertThat(moved.get("categoryId").asString())
                .isEqualTo(second.get("id").asString());
        assertThat(moved.get("names").get("fr").asString()).isEqualTo("Gingembre frais");
        assertProblem(
                api.call(HttpMethod.POST, BASE + "/products/" + UUID.randomUUID() + "/deactivation", null, token),
                404,
                "PRODUCT_NOT_FOUND");
    }

    // --- Unités -----------------------------------------------------------------------------

    @Test
    void createsUnitsWithAnImmutableConversionFactor() {
        String code = code("BAG25");
        JsonNode unit = created(api.call(
                HttpMethod.POST,
                BASE + "/units",
                Map.of("code", code, "names", names("Sac de 25 kg"), "kgFactor", "25", "sortOrder", 9),
                token));
        assertThat(unit.get("kgFactor").asString()).isEqualTo("25.000");

        String noFactor = code("CALABASH");
        JsonNode calabash = created(api.call(
                HttpMethod.POST,
                BASE + "/units",
                Map.of("code", noFactor, "names", names("Calebasse"), "sortOrder", 10),
                token));
        assertThat(calabash.get("kgFactor").isNull()).isTrue();

        // Un facteur envoyé lors d'une modification est ignoré : seuls libellés et ordre changent.
        Map<String, Object> changes = new HashMap<>(Map.of(
                "names",
                names("Sac de 25 kilos"),
                "sortOrder",
                11,
                "version",
                unit.get("version").asLong()));
        changes.put("kgFactor", "30");
        JsonNode updated = api.body(api.call(HttpMethod.PUT, BASE + "/units/" + code, changes, token));
        assertThat(updated.get("kgFactor").asString()).isEqualTo("25.000");
        assertThat(updated.get("names").get("fr").asString()).isEqualTo("Sac de 25 kilos");

        assertProblem(
                api.call(
                        HttpMethod.POST,
                        BASE + "/units",
                        Map.of("code", code("BAD"), "names", names("Négatif"), "kgFactor", "-1", "sortOrder", 1),
                        token),
                400,
                "VALIDATION_FAILED");
        assertProblem(
                api.call(
                        HttpMethod.POST,
                        BASE + "/units",
                        Map.of("code", "KG", "names", names("Doublon"), "sortOrder", 1),
                        token),
                409,
                "CATALOG_CODE_TAKEN");
        assertProblem(api.call(HttpMethod.POST, BASE + "/units/NOPE/activation", null, token), 404, "UNIT_NOT_FOUND");

        api.call(HttpMethod.POST, BASE + "/units/" + code + "/deactivation", null, token);
        assertThat(containsCode(publicCatalog().get("units"), code)).isFalse();
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM audit_logs WHERE action = 'UNIT_DEACTIVATED' AND after_state->>'code' = ?",
                        Integer.class,
                        code))
                .isEqualTo(1);
    }
}
