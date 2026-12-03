package tg.agriconnect.marketplace.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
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
import tg.agriconnect.marketplace.application.PurchaseRequestService;
import tg.agriconnect.storage.PhotoUploads;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Demandes d'achat (ADR 0009) : demandes ciblées, besoins ouverts, droits et expiration. */
@IntegrationTest
class PurchaseRequestApiIntegrationTest {

    static final String REQUESTS = "/api/v1/purchase-requests";
    static final String MINE = "/api/v1/me/purchase-requests";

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
    PurchaseRequestService service;

    UserApiTestSupport api;
    User seller;
    String sellerToken;
    User buyer;
    String buyerToken;
    String listingId;

    @BeforeEach
    void setUp() {
        api = new UserApiTestSupport(mvc, json, jwtEncoder, users);
        seller = api.newUser("Koffi Producteur", RoleCode.PRODUCER);
        sellerToken = api.token(seller);
        buyer = api.newUser("Afi Acheteuse", RoleCode.BUYER);
        buyerToken = api.token(buyer);
        listingId = createListing(sellerToken);
    }

    private static LocalDate today() {
        return LocalDate.now(ZoneOffset.UTC);
    }

    private String createListing(String token) {
        Map<String, Object> fields = new HashMap<>();
        fields.put("productCode", "MAIZE");
        fields.put("quantity", "50");
        fields.put("unitCode", "BAG_100KG");
        fields.put("priceXof", 25_000);
        fields.put("negotiable", true);
        fields.put("availableFrom", today().toString());
        fields.put("regionCode", "PLATEAUX");
        fields.put("photoIds", List.of(PhotoUploads.readyPhoto(api, token)));
        MvcTestResult result = api.call(HttpMethod.POST, "/api/v1/listings", Map.of("listing", fields), token);
        assertThat(result).hasStatus(201);
        return api.body(result).get("id").asString();
    }

    private static Map<String, Object> targeted(String listingId) {
        Map<String, Object> fields = new HashMap<>();
        fields.put("listingId", listingId);
        fields.put("quantity", "20");
        fields.put("unitCode", "BAG_100KG");
        fields.put("proposedPriceXof", 23_000);
        fields.put("neededBy", today().plusDays(10).toString());
        fields.put("message", "  Livraison à Lomé possible ?  ");
        return fields;
    }

    private static Map<String, Object> need(String product, String region) {
        Map<String, Object> fields = new HashMap<>();
        fields.put("productCode", product);
        fields.put("quantity", "2");
        fields.put("unitCode", "TONNE");
        fields.put("regionCode", region);
        return fields;
    }

    private MvcTestResult send(Map<String, Object> fields, String token) {
        return api.call(HttpMethod.POST, REQUESTS, Map.of("request", fields), token);
    }

    private String sent(Map<String, Object> fields, String token) {
        MvcTestResult result = send(fields, token);
        assertThat(result).hasStatus(201);
        return api.body(result).get("id").asString();
    }

    private MvcTestResult act(String id, String action, String token) {
        return api.call(HttpMethod.POST, REQUESTS + "/" + id + "/" + action, null, token);
    }

    private static String code(UserApiTestSupport api, MvcTestResult result) {
        return api.body(result).get("code").asString();
    }

    private static List<String> ids(JsonNode page) {
        List<String> ids = new ArrayList<>();
        page.get("items").forEach(item -> ids.add(item.get("id").asString()));
        return ids;
    }

    @Test
    void buyerSendsATargetedRequestAndTheSellerAcceptsIt() {
        MvcTestResult created = send(targeted(listingId), buyerToken);
        assertThat(created).hasStatus(201);
        JsonNode body = api.body(created);
        String id = body.get("id").asString();
        assertThat(body.get("kind").asString()).isEqualTo("TARGETED");
        assertThat(body.get("status").asString()).isEqualTo("PENDING");
        assertThat(body.get("productCode").asString()).isEqualTo("MAIZE");
        assertThat(body.get("quantity").asString()).isEqualTo("20.000");
        assertThat(body.get("quantityBaseKg").asString()).isEqualTo("2000.000");
        assertThat(body.get("proposedPriceXof").asLong()).isEqualTo(23_000);
        assertThat(body.get("message").asString()).isEqualTo("Livraison à Lomé possible ?");
        assertThat(body.get("seller").get("displayName").asString()).isEqualTo("Koffi Producteur");
        assertThat(body.get("viewerRole").asString()).isEqualTo("BUYER");
        assertThat(api.body(created).toString())
                .doesNotContain(seller.getPhoneE164())
                .doesNotContain(buyer.getPhoneE164());

        JsonNode received = api.body(api.get(MINE + "/received", sellerToken));
        assertThat(ids(received)).containsExactly(id);
        assertThat(received.get("items").get(0).get("viewerRole").asString()).isEqualTo("SELLER");
        assertThat(ids(api.body(api.get(MINE, buyerToken)))).containsExactly(id);

        MvcTestResult accepted = act(id, "accept", sellerToken);
        assertThat(accepted).hasStatusOk();
        assertThat(api.body(accepted).get("status").asString()).isEqualTo("ACCEPTED");
        assertThat(code(api, act(id, "decline", sellerToken))).isEqualTo("PURCHASE_REQUEST_STATUS_CONFLICT");
        assertThat(api.body(api.get(REQUESTS + "/" + id, buyerToken))
                        .get("status")
                        .asString())
                .isEqualTo("ACCEPTED");

        List<String> history = jdbc.queryForList(
                "SELECT coalesce(from_status, '-') || '>' || to_status FROM purchase_request_status_history"
                        + " WHERE purchase_request_id = ?::uuid ORDER BY changed_at, id",
                String.class,
                id);
        assertThat(history).containsExactly("->PENDING", "PENDING>ACCEPTED");
    }

    @Test
    void onePendingRequestPerListingAndBuyer() {
        String first = sent(targeted(listingId), buyerToken);
        MvcTestResult again = send(targeted(listingId), buyerToken);
        assertThat(again).hasStatus(409);
        assertThat(code(api, again)).isEqualTo("PURCHASE_REQUEST_ALREADY_PENDING");

        assertThat(act(first, "cancel", buyerToken)).hasStatusOk();
        assertThat(code(api, act(first, "cancel", buyerToken))).isEqualTo("PURCHASE_REQUEST_STATUS_CONFLICT");
        sent(targeted(listingId), buyerToken);
    }

    @Test
    void sellerDeclines() {
        String id = sent(targeted(listingId), buyerToken);
        MvcTestResult declined = act(id, "decline", sellerToken);
        assertThat(api.body(declined).get("status").asString()).isEqualTo("DECLINED");
        assertThat(code(api, act(id, "cancel", buyerToken))).isEqualTo("PURCHASE_REQUEST_STATUS_CONFLICT");
    }

    @Test
    void rejectsOwnUnavailableOrUnknownListings() {
        User both = api.newUser("Ama Double", RoleCode.PRODUCER, RoleCode.BUYER);
        String bothToken = api.token(both);
        String own = createListing(bothToken);
        MvcTestResult ownRequest = send(targeted(own), bothToken);
        assertThat(ownRequest).hasStatus(422);
        assertThat(code(api, ownRequest)).isEqualTo("PURCHASE_REQUEST_OWN_LISTING");

        api.call(HttpMethod.POST, "/api/v1/listings/" + listingId + "/pause", null, sellerToken);
        MvcTestResult paused = send(targeted(listingId), buyerToken);
        assertThat(paused).hasStatus(404);
        assertThat(code(api, paused)).isEqualTo("LISTING_NOT_FOUND");

        assertThat(send(targeted(UUID.randomUUID().toString()), buyerToken)).hasStatus(404);
    }

    @Test
    void onlyThePartiesSeeATargetedRequestAndEachOnlyDoesItsOwnPart() {
        String id = sent(targeted(listingId), buyerToken);
        User otherProducer = api.newUser("Autre Producteur", RoleCode.PRODUCER);
        String otherProducerToken = api.token(otherProducer);
        String otherBuyerToken = api.tokenFor(RoleCode.BUYER);

        // Tiers : la demande n'existe pas pour eux.
        assertThat(api.get(REQUESTS + "/" + id, otherProducerToken)).hasStatus(404);
        assertThat(api.get(REQUESTS + "/" + id, otherBuyerToken)).hasStatus(404);
        assertThat(act(id, "accept", otherProducerToken)).hasStatus(404);
        assertThat(act(id, "cancel", otherBuyerToken)).hasStatus(404);
        assertThat(ids(api.body(api.get(MINE + "/received", otherProducerToken))))
                .doesNotContain(id);

        // Rôle sans la permission.
        assertThat(act(id, "accept", buyerToken)).hasStatus(403);
        assertThat(send(targeted(listingId), sellerToken)).hasStatus(403);
        assertThat(api.get(MINE + "/received", buyerToken)).hasStatus(403);

        // Partie visible, mais action réservée à l'autre.
        User both = api.newUser("Ama Double", RoleCode.PRODUCER, RoleCode.BUYER);
        String bothToken = api.token(both);
        String mine = sent(targeted(listingId), bothToken);
        MvcTestResult acceptsOwn = act(mine, "accept", bothToken);
        assertThat(acceptsOwn).hasStatus(403);
        assertThat(code(api, acceptsOwn)).isEqualTo("PURCHASE_REQUEST_NOT_ALLOWED");

        assertThat(api.get(REQUESTS + "/" + id, null)).hasStatus(401);
    }

    @Test
    void sellerCannotCancelTheBuyersRequest() {
        User sellerBuyer = api.newUser("Kossi Mixte", RoleCode.PRODUCER, RoleCode.BUYER);
        String sellerBuyerToken = api.token(sellerBuyer);
        String listing = createListing(sellerBuyerToken);
        String id = sent(targeted(listing), buyerToken);
        MvcTestResult cancel = act(id, "cancel", sellerBuyerToken);
        assertThat(cancel).hasStatus(403);
        assertThat(code(api, cancel)).isEqualTo("PURCHASE_REQUEST_NOT_ALLOWED");
    }

    @Test
    void producersSeeOpenNeedsUntilTheBuyerClosesThem() {
        String need = sent(need("SESAME", "SAVANES"), buyerToken);
        JsonNode created = api.body(api.get(REQUESTS + "/" + need, buyerToken));
        assertThat(created.get("kind").asString()).isEqualTo("OPEN");
        assertThat(created.get("status").asString()).isEqualTo("OPEN");
        assertThat(created.get("seller").isNull()).isTrue();

        JsonNode page = api.body(api.get(REQUESTS + "?productCode=SESAME&regionCode=SAVANES", sellerToken));
        assertThat(ids(page)).contains(need);
        assertThat(ids(api.body(api.get(REQUESTS + "?categoryCode=CEREALS", sellerToken))))
                .doesNotContain(need);
        JsonNode seen = api.body(api.get(REQUESTS + "/" + need, sellerToken));
        assertThat(seen.get("viewerRole").asString()).isEqualTo("PRODUCER");
        assertThat(seen.get("buyer").get("displayName").asString()).isEqualTo("Afi Acheteuse");

        // Un acheteur ne parcourt pas les besoins des autres, et un producteur ne les accepte pas.
        assertThat(api.get(REQUESTS, api.tokenFor(RoleCode.BUYER))).hasStatus(403);
        assertThat(api.get(REQUESTS + "/" + need, api.tokenFor(RoleCode.BUYER))).hasStatus(404);
        assertThat(code(api, act(need, "accept", sellerToken))).isEqualTo("PURCHASE_REQUEST_NOT_ALLOWED");

        MvcTestResult closed = act(need, "cancel", buyerToken);
        assertThat(api.body(closed).get("status").asString()).isEqualTo("CLOSED");
        assertThat(ids(api.body(api.get(REQUESTS + "?productCode=SESAME", sellerToken))))
                .doesNotContain(need);
        assertThat(api.get(REQUESTS + "/" + need, sellerToken)).hasStatus(404);
    }

    @Test
    void needsOfASuspendedBuyerDisappear() {
        String need = sent(need("SESAME", "KARA"), buyerToken);
        jdbc.update("UPDATE users SET account_status = 'SUSPENDED' WHERE id = ?", buyer.getId());
        assertThat(ids(api.body(api.get(REQUESTS + "?productCode=SESAME&regionCode=KARA", sellerToken))))
                .doesNotContain(need);
        assertThat(api.get(REQUESTS + "/" + need, sellerToken)).hasStatus(404);
    }

    @Test
    void validatesInput() {
        Map<String, Object> noRegion = need("SESAME", null);
        noRegion.remove("regionCode");
        MvcTestResult missingRegion = send(noRegion, buyerToken);
        assertThat(missingRegion).hasStatus(400);
        assertThat(code(api, missingRegion)).isEqualTo("PURCHASE_REQUEST_INVALID");

        assertThat(code(api, send(need("UNKNOWN_PRODUCT", "KARA"), buyerToken))).isEqualTo("PURCHASE_REQUEST_INVALID");
        assertThat(code(api, send(need("SESAME", "ATLANTIS"), buyerToken))).isEqualTo("PURCHASE_REQUEST_INVALID");

        Map<String, Object> past = targeted(listingId);
        past.put("neededBy", today().minusDays(1).toString());
        assertThat(code(api, send(past, buyerToken))).isEqualTo("PURCHASE_REQUEST_INVALID");

        Map<String, Object> badQuantity = targeted(listingId);
        badQuantity.put("quantity", "0");
        assertThat(send(badQuantity, buyerToken)).hasStatus(400);

        Map<String, Object> longMessage = targeted(listingId);
        longMessage.put("message", "x".repeat(501));
        assertThat(send(longMessage, buyerToken)).hasStatus(400);

        Map<String, Object> zeroPrice = targeted(listingId);
        zeroPrice.put("proposedPriceXof", 0);
        assertThat(send(zeroPrice, buyerToken)).hasStatus(400);

        assertThat(api.get(MINE + "?status=WHATEVER", buyerToken)).hasStatus(400);
        assertThat(api.get(MINE + "?sort=buyerId", buyerToken)).hasStatus(400);
    }

    @Test
    void creationIsIdempotentAndAcceptsAClientId() {
        String clientId = UUID.randomUUID().toString();
        Map<String, Object> body = Map.of("id", clientId, "request", need("SESAME", "CENTRALE"));
        Map<String, String> key = Map.of("Idempotency-Key", UUID.randomUUID().toString());
        MvcTestResult first = api.call(HttpMethod.POST, REQUESTS, body, buyerToken, key);
        MvcTestResult replay = api.call(HttpMethod.POST, REQUESTS, body, buyerToken, key);
        assertThat(first).hasStatus(201);
        assertThat(replay).hasStatus(201);
        assertThat(api.body(first).get("id").asString()).isEqualTo(clientId);
        assertThat(api.body(replay).get("id").asString()).isEqualTo(clientId);

        MvcTestResult reused = api.call(HttpMethod.POST, REQUESTS, body, buyerToken);
        assertThat(reused).hasStatus(409);
        assertThat(code(api, reused)).isEqualTo("PURCHASE_REQUEST_ALREADY_EXISTS");
    }

    @Test
    void dueRequestsExpire() {
        String pending = sent(targeted(listingId), buyerToken);
        String need = sent(need("SESAME", "MARITIME"), buyerToken);
        jdbc.update(
                "UPDATE purchase_requests SET expires_at = now() - interval '1 minute' WHERE id IN (?::uuid, ?::uuid)",
                pending,
                need);

        // Déjà échue : invisible des producteurs avant même le passage planifié.
        assertThat(api.get(REQUESTS + "/" + need, sellerToken)).hasStatus(404);
        assertThat(service.expireDueRequests()).isGreaterThanOrEqualTo(2);

        assertThat(api.body(api.get(REQUESTS + "/" + pending, buyerToken))
                        .get("status")
                        .asString())
                .isEqualTo("EXPIRED");
        assertThat(api.body(api.get(REQUESTS + "/" + need, buyerToken))
                        .get("status")
                        .asString())
                .isEqualTo("EXPIRED");
        assertThat(code(api, act(pending, "accept", sellerToken))).isEqualTo("PURCHASE_REQUEST_STATUS_CONFLICT");
        // Une nouvelle demande devient possible.
        sent(targeted(listingId), buyerToken);
    }
}
