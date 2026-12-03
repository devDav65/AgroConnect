package tg.agriconnect.marketplace.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashMap;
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
import tg.agriconnect.UserApiTestSupport;
import tg.agriconnect.identity.domain.RoleCode;
import tg.agriconnect.identity.domain.User;
import tg.agriconnect.identity.infrastructure.UserRepository;
import tg.agriconnect.marketplace.application.ListingService;
import tg.agriconnect.storage.PhotoUploads;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Annonces : création, idempotence, propriété (403/404), statuts, expiration, confidentialité. */
@IntegrationTest
class ListingApiIntegrationTest {

    static final String LISTINGS = "/api/v1/listings";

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

    @Autowired
    ListingService listingService;

    UserApiTestSupport api;
    User seller;
    String sellerToken;

    @BeforeEach
    void setUp() {
        api = new UserApiTestSupport(mvc, json, jwtEncoder, users);
        seller = api.newUser("Koffi Producteur", RoleCode.PRODUCER);
        sellerToken = api.token(seller);
    }

    private static LocalDate today() {
        return LocalDate.now(ZoneOffset.UTC);
    }

    private Map<String, Object> fields(String token) {
        Map<String, Object> fields = new HashMap<>();
        fields.put("productCode", "MAIZE");
        fields.put("description", "Maïs jaune bien sec");
        fields.put("quantity", "50");
        fields.put("unitCode", "BAG_100KG");
        fields.put("priceXof", 25_000);
        fields.put("negotiable", true);
        fields.put("availableFrom", today().toString());
        fields.put("regionCode", "PLATEAUX");
        fields.put("locality", "Atakpamé");
        fields.put("location", Map.of("latitude", 7.5333, "longitude", 1.1333));
        fields.put("photoIds", List.of(PhotoUploads.readyPhoto(api, token)));
        return fields;
    }

    private MvcTestResult create(String token, Map<String, Object> fields) {
        return api.call(HttpMethod.POST, LISTINGS, Map.of("listing", fields), token);
    }

    private JsonNode createOk(String token) {
        MvcTestResult result = create(token, fields(token));
        assertThat(result).hasStatus(201);
        return api.body(result);
    }

    private String code(MvcTestResult result) {
        return api.body(result).get("code").asString();
    }

    private List<String> history(String listingId) {
        return jdbc.queryForList(
                "SELECT to_status FROM listing_status_history WHERE listing_id = ?::uuid ORDER BY changed_at, id",
                String.class,
                listingId);
    }

    @Test
    void publishesAListingWithNormalizedQuantityAndHistory() {
        JsonNode listing = createOk(sellerToken);

        assertThat(listing.get("status").asString()).isEqualTo("PUBLISHED");
        assertThat(listing.get("quantity").asString()).isEqualTo("50.000");
        assertThat(listing.get("quantityBaseKg").asString()).isEqualTo("5000.000");
        assertThat(listing.get("priceXof").asLong()).isEqualTo(25_000);
        assertThat(listing.get("productCode").asString()).isEqualTo("MAIZE");
        assertThat(listing.get("categoryCode").asString()).isEqualTo("CEREALS");
        assertThat(listing.get("mine").asBoolean()).isTrue();
        assertThat(listing.get("location").get("latitude").asDouble()).isEqualTo(7.5333);
        assertThat(listing.get("photos")).hasSize(1);
        assertThat(listing.get("photos").get(0).get("thumbnailUrl").asString()).contains("X-Amz-Signature");
        assertThat(LocalDate.ofInstant(
                        java.time.Instant.parse(listing.get("expiresAt").asString()), ZoneOffset.UTC))
                .isEqualTo(today().plusDays(60));
        assertThat(history(listing.get("id").asString())).containsExactly("PUBLISHED");
    }

    @Test
    void theExactLocationAndThePhoneAreNeverShownToOthers() throws Exception {
        String id = createOk(sellerToken).get("id").asString();

        MvcTestResult anonymous = api.get(LISTINGS + "/" + id, null);
        assertThat(anonymous).hasStatusOk();
        JsonNode publicView = api.body(anonymous);
        assertThat(publicView.get("location").isNull()).isTrue();
        assertThat(publicView.get("mine").asBoolean()).isFalse();
        assertThat(publicView.get("seller").get("displayName").asString()).isEqualTo("Koffi Producteur");
        String raw = anonymous.getResponse().getContentAsString();
        assertThat(raw).doesNotContain(seller.getPhoneE164()).doesNotContain("7.5333");

        JsonNode buyerView = api.body(api.get(LISTINGS + "/" + id, api.tokenFor(RoleCode.BUYER)));
        assertThat(buyerView.get("location").isNull()).isTrue();
    }

    @Test
    void unitsWithoutReliableConversionHaveNoKgQuantity() {
        Map<String, Object> fields = fields(sellerToken);
        fields.put("unitCode", "BASIN");
        fields.put("quantity", "12.5");
        JsonNode listing = api.body(create(sellerToken, fields));
        assertThat(listing.get("quantity").asString()).isEqualTo("12.500");
        assertThat(listing.get("quantityBaseKg").isNull()).isTrue();
    }

    @Test
    void replaysTheCreationWithTheSameIdempotencyKey() {
        Map<String, Object> body = Map.of("listing", fields(sellerToken));
        Map<String, String> key = Map.of("Idempotency-Key", UUID.randomUUID().toString());

        MvcTestResult first = api.call(HttpMethod.POST, LISTINGS, body, sellerToken, key);
        MvcTestResult second = api.call(HttpMethod.POST, LISTINGS, body, sellerToken, key);

        assertThat(first).hasStatus(201);
        assertThat(second).hasStatus(201).hasHeader("Idempotent-Replayed", "true");
        assertThat(api.body(second).get("id").asString())
                .isEqualTo(api.body(first).get("id").asString());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM listings WHERE seller_id = ?", Long.class, seller.getId()))
                .isEqualTo(1);
    }

    @Test
    void acceptsAClientGeneratedIdOnlyOnce() {
        UUID id = UUID.randomUUID();
        MvcTestResult first =
                api.call(HttpMethod.POST, LISTINGS, Map.of("id", id, "listing", fields(sellerToken)), sellerToken);
        assertThat(first).hasStatus(201);
        assertThat(api.body(first).get("id").asString()).isEqualTo(id.toString());

        MvcTestResult again =
                api.call(HttpMethod.POST, LISTINGS, Map.of("id", id, "listing", fields(sellerToken)), sellerToken);
        assertThat(again).hasStatus(409);
        assertThat(code(again)).isEqualTo("LISTING_ALREADY_EXISTS");
    }

    @Test
    void validatesTheContent() {
        Map<String, Object> fields = fields(sellerToken);

        for (String quantity : List.of("0", "1.2345", "-3", "abc", "0.000")) {
            fields.put("quantity", quantity);
            assertThat(code(create(sellerToken, fields))).as(quantity).isEqualTo("VALIDATION_FAILED");
        }
        fields.put("quantity", "10");

        fields.put("productCode", "NO_SUCH_PRODUCT");
        assertThat(code(create(sellerToken, fields))).isEqualTo("LISTING_PRODUCT_INVALID");
        fields.put("productCode", "MAIZE");

        fields.put("unitCode", "NO_SUCH_UNIT");
        assertThat(code(create(sellerToken, fields))).isEqualTo("LISTING_UNIT_INVALID");
        fields.put("unitCode", "KG");

        fields.put("regionCode", "ATLANTIS");
        assertThat(code(create(sellerToken, fields))).isEqualTo("LISTING_REGION_INVALID");
        fields.put("regionCode", "MARITIME");

        fields.put("availableUntil", today().minusDays(1).toString());
        fields.put("availableFrom", today().minusDays(10).toString());
        assertThat(code(create(sellerToken, fields))).isEqualTo("LISTING_AVAILABILITY_INVALID");
        fields.put("availableFrom", today().plusDays(400).toString());
        fields.remove("availableUntil");
        assertThat(code(create(sellerToken, fields))).isEqualTo("LISTING_AVAILABILITY_INVALID");
        fields.put("availableFrom", today().toString());

        fields.put("priceXof", 0);
        assertThat(code(create(sellerToken, fields))).isEqualTo("VALIDATION_FAILED");
        fields.put("priceXof", 1000);

        fields.put("location", Map.of("latitude", 95, "longitude", 1));
        assertThat(code(create(sellerToken, fields))).isEqualTo("VALIDATION_FAILED");
        fields.remove("location");

        fields.put("photoIds", List.of());
        assertThat(code(create(sellerToken, fields))).isEqualTo("VALIDATION_FAILED");
        UUID photo = PhotoUploads.readyPhoto(api, sellerToken);
        fields.put("photoIds", List.of(photo, photo));
        assertThat(code(create(sellerToken, fields))).isEqualTo("LISTING_PHOTOS_INVALID");
    }

    @Test
    void photosMustBeMineAndUnused() {
        String other = api.tokenFor(RoleCode.PRODUCER);
        Map<String, Object> fields = fields(sellerToken);
        fields.put("photoIds", List.of(PhotoUploads.readyPhoto(api, other)));
        assertThat(code(create(sellerToken, fields))).isEqualTo("MEDIA_NOT_FOUND");

        JsonNode first = createOk(sellerToken);
        fields.put("photoIds", List.of(first.get("photos").get(0).get("id").asString()));
        MvcTestResult reused = create(sellerToken, fields);
        assertThat(reused).hasStatus(409);
        assertThat(code(reused)).isEqualTo("LISTING_PHOTO_IN_USE");
    }

    @Test
    void onlyProducersPublishAndOnlyTheSellerChangesAListing() {
        // Corps valide : la validation passe avant @PreAuthorize.
        assertThat(create(api.tokenFor(RoleCode.BUYER), fields(sellerToken))).hasStatus(403);
        assertThat(api.call(HttpMethod.POST, LISTINGS, Map.of("listing", Map.of()), null))
                .hasStatus(401);

        String id = createOk(sellerToken).get("id").asString();
        String other = api.tokenFor(RoleCode.PRODUCER);

        // Visible (publiée) mais d'un autre : 403.
        MvcTestResult forbidden = api.call(HttpMethod.POST, LISTINGS + "/" + id + "/pause", null, other);
        assertThat(forbidden).hasStatus(403);
        assertThat(code(forbidden)).isEqualTo("LISTING_NOT_OWNED");
        assertThat(api.call(HttpMethod.DELETE, LISTINGS + "/" + id, null, other))
                .hasStatus(403);

        // En pause : n'existe plus pour les autres (404), toujours visible pour le vendeur.
        assertThat(api.call(HttpMethod.POST, LISTINGS + "/" + id + "/pause", null, sellerToken))
                .hasStatusOk();
        assertThat(api.get(LISTINGS + "/" + id, other)).hasStatus(404);
        assertThat(api.get(LISTINGS + "/" + id, null)).hasStatus(404);
        assertThat(api.call(HttpMethod.POST, LISTINGS + "/" + id + "/close", null, other))
                .hasStatus(404);
        assertThat(api.get(LISTINGS + "/" + id, sellerToken)).hasStatusOk();
    }

    @Test
    void followsTheStatusLifecycle() {
        String id = createOk(sellerToken).get("id").asString();
        String base = LISTINGS + "/" + id;

        assertThat(api.body(api.call(HttpMethod.POST, base + "/pause", null, sellerToken))
                        .get("status")
                        .asString())
                .isEqualTo("PAUSED");
        assertThat(code(api.call(HttpMethod.POST, base + "/pause", null, sellerToken)))
                .isEqualTo("LISTING_STATUS_CONFLICT");
        assertThat(api.body(api.call(HttpMethod.POST, base + "/resume", null, sellerToken))
                        .get("status")
                        .asString())
                .isEqualTo("PUBLISHED");
        assertThat(api.body(api.call(HttpMethod.POST, base + "/close", null, sellerToken))
                        .get("status")
                        .asString())
                .isEqualTo("CLOSED");
        assertThat(code(api.call(HttpMethod.POST, base + "/resume", null, sellerToken)))
                .isEqualTo("LISTING_STATUS_CONFLICT");
        JsonNode current = api.body(api.get(base, sellerToken));
        MvcTestResult updateClosed = api.call(
                HttpMethod.PUT,
                base,
                Map.of(
                        "listing",
                        fields(sellerToken),
                        "version",
                        current.get("version").asLong()),
                sellerToken);
        assertThat(code(updateClosed)).isEqualTo("LISTING_STATUS_CONFLICT");

        assertThat(api.call(HttpMethod.DELETE, base, null, sellerToken)).hasStatus(204);
        assertThat(api.get(base, sellerToken)).hasStatus(404);
        assertThat(history(id)).containsExactly("PUBLISHED", "PAUSED", "PUBLISHED", "CLOSED", "DELETED");
    }

    @Test
    void updatesWithOptimisticLocking() {
        JsonNode listing = createOk(sellerToken);
        String base = LISTINGS + "/" + listing.get("id").asString();
        long version = listing.get("version").asLong();
        Map<String, Object> fields = fields(sellerToken);
        fields.put("priceXof", 27_500);
        fields.put("quantity", "40");

        MvcTestResult updated =
                api.call(HttpMethod.PUT, base, Map.of("listing", fields, "version", version), sellerToken);
        assertThat(updated).hasStatusOk();
        assertThat(api.body(updated).get("priceXof").asLong()).isEqualTo(27_500);
        assertThat(api.body(updated).get("quantityBaseKg").asString()).isEqualTo("4000.000");

        MvcTestResult stale =
                api.call(HttpMethod.PUT, base, Map.of("listing", fields, "version", version), sellerToken);
        assertThat(stale).hasStatus(409);
        assertThat(code(stale)).isEqualTo("CONFLICT");
    }

    @Test
    void expiredListingsCanBeExtendedThenResumed() {
        String id = createOk(sellerToken).get("id").asString();
        String base = LISTINGS + "/" + id;
        jdbc.update("UPDATE listings SET expires_at = now() - interval '1 minute' WHERE id = ?::uuid", id);

        assertThat(listingService.expireDueListings()).isGreaterThanOrEqualTo(1);
        JsonNode expired = api.body(api.get(base, sellerToken));
        assertThat(expired.get("status").asString()).isEqualTo("EXPIRED");
        assertThat(api.get(base, null)).hasStatus(404);
        assertThat(code(api.call(HttpMethod.POST, base + "/resume", null, sellerToken)))
                .isEqualTo("LISTING_EXPIRED");

        Map<String, Object> fields = fields(sellerToken);
        fields.put("availableUntil", today().plusDays(30).toString());
        assertThat(api.call(
                        HttpMethod.PUT,
                        base,
                        Map.of(
                                "listing",
                                fields,
                                "version",
                                expired.get("version").asLong()),
                        sellerToken))
                .hasStatusOk();
        assertThat(api.body(api.call(HttpMethod.POST, base + "/resume", null, sellerToken))
                        .get("status")
                        .asString())
                .isEqualTo("PUBLISHED");
        assertThat(history(id)).containsExactly("PUBLISHED", "EXPIRED", "PUBLISHED");
    }

    @Test
    void listsOnlyMyListingsWithAStatusFilter() {
        String first = createOk(sellerToken).get("id").asString();
        createOk(sellerToken);
        createOk(api.tokenFor(RoleCode.PRODUCER));
        api.call(HttpMethod.POST, LISTINGS + "/" + first + "/pause", null, sellerToken);

        JsonNode all = api.body(api.get("/api/v1/me/listings", sellerToken));
        assertThat(all.get("totalElements").asLong()).isEqualTo(2);
        JsonNode paused = api.body(api.get("/api/v1/me/listings?status=PAUSED", sellerToken));
        assertThat(paused.get("items")).hasSize(1);
        assertThat(paused.get("items").get(0).get("id").asString()).isEqualTo(first);
        assertThat(api.get("/api/v1/me/listings", api.tokenFor(RoleCode.BUYER))).hasStatus(403);
    }

    @Test
    void listingsOfASuspendedSellerDisappear() {
        String id = createOk(sellerToken).get("id").asString();
        jdbc.update("UPDATE users SET account_status = 'SUSPENDED' WHERE id = ?", seller.getId());
        assertThat(api.get(LISTINGS + "/" + id, null)).hasStatus(404);
    }
}
