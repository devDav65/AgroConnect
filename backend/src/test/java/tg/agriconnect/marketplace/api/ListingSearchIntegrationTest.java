package tg.agriconnect.marketplace.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tg.agriconnect.IntegrationTest;
import tg.agriconnect.UserApiTestSupport;
import tg.agriconnect.identity.domain.RoleCode;
import tg.agriconnect.identity.domain.User;
import tg.agriconnect.identity.infrastructure.UserRepository;
import tg.agriconnect.storage.PhotoUploads;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Recherche publique. Chaque test isole ses annonces par un marqueur aléatoire dans la description
 * (la base est partagée avec les autres tests).
 */
@IntegrationTest
class ListingSearchIntegrationTest {

    static final String LISTINGS = "/api/v1/listings";
    static final double LOME_LAT = 6.1319;
    static final double LOME_LNG = 1.2228;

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

    UserApiTestSupport api;
    User seller;
    String token;
    String marker;
    String maize;
    String soybean;
    String cassava;

    @BeforeEach
    void setUp() {
        api = new UserApiTestSupport(mvc, json, jwtEncoder, users);
        seller = api.newUser("Ama Productrice", RoleCode.PRODUCER);
        token = api.token(seller);
        marker = randomLetters(10);
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        maize = create(
                "MAIZE", "50", "BAG_100KG", 25_000, "PLATEAUX", today, Map.of("latitude", 7.5333, "longitude", 1.1333));
        soybean = create(
                "SOYBEAN",
                "200",
                "KG",
                400,
                "MARITIME",
                today.plusDays(30),
                Map.of("latitude", LOME_LAT, "longitude", LOME_LNG));
        cassava = create("CASSAVA", "10", "BASIN", 3_000, "SAVANES", today, null);
    }

    private static String randomLetters(int length) {
        StringBuilder letters = new StringBuilder();
        for (int i = 0; i < length; i++) {
            letters.append((char) ('a' + ThreadLocalRandom.current().nextInt(26)));
        }
        return letters.toString();
    }

    private String create(
            String product,
            String quantity,
            String unit,
            long price,
            String region,
            LocalDate from,
            Map<String, Object> location) {
        Map<String, Object> fields = new HashMap<>();
        fields.put("productCode", product);
        fields.put("description", "Récolte é" + marker + " de qualité");
        fields.put("quantity", quantity);
        fields.put("unitCode", unit);
        fields.put("priceXof", price);
        fields.put("negotiable", false);
        fields.put("availableFrom", from.toString());
        fields.put("regionCode", region);
        if (location != null) {
            fields.put("location", location);
        }
        fields.put("photoIds", List.of(PhotoUploads.readyPhoto(api, token)));
        MvcTestResult result = api.call(HttpMethod.POST, LISTINGS, Map.of("listing", fields), token);
        assertThat(result).hasStatus(201);
        return api.body(result).get("id").asString();
    }

    private JsonNode search(String query) {
        MvcTestResult result = api.get(LISTINGS + "?q=e" + marker + query, null);
        assertThat(result).hasStatusOk();
        return api.body(result);
    }

    private static List<String> ids(JsonNode page) {
        List<String> ids = new ArrayList<>();
        page.get("items").forEach(item -> ids.add(item.get("id").asString()));
        return ids;
    }

    @Test
    void findsListingsByTextWithoutAccentsAndAnonymously() {
        JsonNode page = search("");
        assertThat(ids(page)).containsExactlyInAnyOrder(maize, soybean, cassava);
        assertThat(page.get("totalElements").asLong()).isEqualTo(3);
        // « é<marqueur> » dans la description, cherché sans accent.
        assertThat(ids(search(""))).hasSize(3);
    }

    @Test
    void toleratesATypo() {
        char[] typo = ("e" + marker).toCharArray();
        typo[5] = typo[5] == 'z' ? 'y' : (char) (typo[5] + 1);
        JsonNode page = api.body(api.get(LISTINGS + "?q=" + new String(typo), null));
        assertThat(ids(page)).contains(maize, soybean, cassava);
    }

    @Test
    void filtersByCatalogRegionPriceQuantityAndAvailability() {
        assertThat(ids(search("&categoryCode=CEREALS"))).containsExactly(maize);
        assertThat(ids(search("&productCode=SOYBEAN"))).containsExactly(soybean);
        assertThat(ids(search("&regionCode=SAVANES"))).containsExactly(cassava);
        assertThat(ids(search("&minPriceXof=1000&maxPriceXof=5000"))).containsExactly(cassava);
        // Seules les annonces avec conversion fiable ont une quantité en kg.
        assertThat(ids(search("&minQuantityKg=1000"))).containsExactly(maize);
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        assertThat(ids(search("&availableBy=" + today))).containsExactlyInAnyOrder(maize, cassava);
    }

    @Test
    void sortsByPrice() {
        assertThat(ids(search("&sort=priceXof,asc"))).containsExactly(soybean, cassava, maize);
        assertThat(ids(search("&sort=priceXof,desc"))).containsExactly(maize, cassava, soybean);
    }

    @Test
    void givesARoundedDistanceButNeverTheLocation() throws Exception {
        MvcTestResult result = api.get(
                LISTINGS + "?q=e" + marker + "&latitude=" + LOME_LAT + "&longitude=" + LOME_LNG + "&sort=distance",
                null);
        JsonNode page = api.body(result);

        assertThat(ids(page)).containsExactly(soybean, maize, cassava);
        JsonNode items = page.get("items");
        assertThat(items.get(0).get("distanceKm").asInt()).isZero();
        assertThat(items.get(1).get("distanceKm").asInt()).isBetween(150, 162);
        assertThat(items.get(2).get("distanceKm").isNull()).isTrue();
        items.forEach(item -> assertThat(item.get("location").isNull()).isTrue());
        assertThat(result.getResponse().getContentAsString())
                .doesNotContain("7.5333")
                .doesNotContain(seller.getPhoneE164());

        JsonNode nearby = search("&latitude=" + LOME_LAT + "&longitude=" + LOME_LNG + "&radiusKm=50");
        assertThat(ids(nearby)).containsExactly(soybean);
    }

    @Test
    void hidesPausedDeletedAndSuspendedListings() {
        api.call(HttpMethod.POST, LISTINGS + "/" + maize + "/pause", null, token);
        api.call(HttpMethod.DELETE, LISTINGS + "/" + soybean, null, token);
        assertThat(ids(search(""))).containsExactly(cassava);

        jdbc.update("UPDATE users SET account_status = 'SUSPENDED' WHERE id = ?", seller.getId());
        assertThat(ids(search(""))).isEmpty();
    }

    @Test
    void rejectsInvalidParameters() {
        assertThat(api.get(LISTINGS + "?sort=distance", null)).hasStatus(400);
        assertThat(api.get(LISTINGS + "?radiusKm=10", null)).hasStatus(400);
        assertThat(api.get(LISTINGS + "?latitude=6.1", null)).hasStatus(400);
        assertThat(api.get(LISTINGS + "?sort=sellerId", null)).hasStatus(400);
        assertThat(api.get(LISTINGS + "?regionCode=drop table", null)).hasStatus(400);
        assertThat(api.get(LISTINGS + "?size=500", null)).hasStatus(400);
        // Caractères spéciaux de LIKE : du texte, pas des jokers (« %% » ne renvoie pas tout).
        assertThat(api.body(api.get(LISTINGS + "?q=%25%25", null))
                        .get("totalElements")
                        .asLong())
                .isZero();
    }
}
