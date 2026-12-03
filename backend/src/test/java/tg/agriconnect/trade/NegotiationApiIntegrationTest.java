package tg.agriconnect.trade;

import static org.assertj.core.api.Assertions.assertThat;
import static tg.agriconnect.trade.TradeTestSupport.NEGOTIATIONS;
import static tg.agriconnect.trade.TradeTestSupport.offer;
import static tg.agriconnect.trade.TradeTestSupport.today;

import java.util.HashMap;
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
import tg.agriconnect.trade.application.NegotiationService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Négociations (ADR 0010) : ouverture, offres alternées, rupture, droits, expiration. */
@IntegrationTest
class NegotiationApiIntegrationTest {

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
    NegotiationService service;

    UserApiTestSupport api;
    TradeTestSupport trade;
    User seller;
    String sellerToken;
    User buyer;
    String buyerToken;
    String listingId;
    String requestId;

    @BeforeEach
    void setUp() {
        api = new UserApiTestSupport(mvc, json, jwtEncoder, users);
        trade = new TradeTestSupport(api);
        seller = api.newUser("Koffi Producteur", RoleCode.PRODUCER);
        sellerToken = api.token(seller);
        buyer = api.newUser("Afi Acheteuse", RoleCode.BUYER);
        buyerToken = api.token(buyer);
        listingId = trade.listing(sellerToken, "50");
        requestId = trade.acceptedRequest(listingId, buyerToken, sellerToken);
    }

    private JsonNode get(String id, String token) {
        MvcTestResult result = api.get(NEGOTIATIONS + "/" + id, token);
        assertThat(result).hasStatusOk();
        return api.body(result);
    }

    @Test
    void partiesAlternateOffersUntilOneBreaksOff() {
        Map<String, Object> first = offer("20", 23_000);
        first.put("deliveryDate", today().plusDays(7).toString());
        first.put("note", "  Livraison à Lomé  ");
        MvcTestResult opened = trade.open(requestId, null, first, buyerToken);
        assertThat(opened).hasStatus(201);
        JsonNode body = api.body(opened);
        String id = body.get("id").asString();
        assertThat(body.get("status").asString()).isEqualTo("OPEN");
        assertThat(body.get("listingId").asString()).isEqualTo(listingId);
        assertThat(body.get("unitCode").asString()).isEqualTo("BAG_100KG");
        assertThat(body.get("yourTurn").asBoolean()).isFalse();
        assertThat(body.get("viewerRole").asString()).isEqualTo("BUYER");
        JsonNode last = body.get("lastOffer");
        assertThat(last.get("author").asString()).isEqualTo("BUYER");
        assertThat(last.get("quantity").asString()).isEqualTo("20.000");
        assertThat(last.get("quantityBaseKg").asString()).isEqualTo("2000.000");
        assertThat(last.get("totalXof").asLong()).isEqualTo(460_000);
        assertThat(last.get("note").asString()).isEqualTo("Livraison à Lomé");
        assertThat(body.toString()).doesNotContain(seller.getPhoneE164()).doesNotContain(buyer.getPhoneE164());

        // Pas deux offres de suite.
        long version = body.get("version").asLong();
        assertThat(trade.code(trade.counter(id, version, offer("20", 22_000), buyerToken)))
                .isEqualTo("NEGOTIATION_NOT_YOUR_TURN");

        JsonNode sellerView = get(id, sellerToken);
        assertThat(sellerView.get("yourTurn").asBoolean()).isTrue();
        assertThat(sellerView.get("viewerRole").asString()).isEqualTo("SELLER");
        MvcTestResult countered =
                trade.counter(id, sellerView.get("version").asLong(), offer("20", 24_000), sellerToken);
        assertThat(countered).hasStatus(201);
        JsonNode afterCounter = api.body(countered);
        assertThat(afterCounter.get("offers")).hasSize(2);
        assertThat(afterCounter.get("offers").get(1).get("author").asString()).isEqualTo("SELLER");

        // Version périmée.
        assertThat(trade.code(trade.counter(id, version, offer("20", 23_500), buyerToken)))
                .isEqualTo("CONFLICT");

        MvcTestResult broken = api.call(
                HttpMethod.POST,
                NEGOTIATIONS + "/" + id + "/break",
                Map.of("version", afterCounter.get("version").asLong()),
                buyerToken);
        assertThat(api.body(broken).get("status").asString()).isEqualTo("BROKEN");
        JsonNode ended = get(id, sellerToken);
        assertThat(ended.get("yourTurn").asBoolean()).isFalse();
        assertThat(trade.code(trade.counter(id, ended.get("version").asLong(), offer("20", 23_500), sellerToken)))
                .isEqualTo("NEGOTIATION_STATUS_CONFLICT");

        JsonNode mine = api.body(api.get("/api/v1/me/negotiations?purchaseRequestId=" + requestId, sellerToken));
        assertThat(mine.get("items")).hasSize(1);
        assertThat(mine.get("items").get(0).get("offers")).isEmpty();
        assertThat(mine.get("items").get(0).get("lastOffer").get("unitPriceXof").asLong())
                .isEqualTo(24_000);
    }

    @Test
    void sellerCanOpenTooButOnlyOnceAndOnlyOnAnAcceptedRequest() {
        assertThat(trade.open(requestId, null, offer("20", 25_000), sellerToken))
                .hasStatus(201);
        MvcTestResult again = trade.open(requestId, null, offer("20", 24_000), buyerToken);
        assertThat(again).hasStatus(409);
        assertThat(trade.code(again)).isEqualTo("NEGOTIATION_ALREADY_EXISTS");

        // Demande encore en attente.
        User other = api.newUser("Yao Acheteur", RoleCode.BUYER);
        String otherToken = api.token(other);
        MvcTestResult pending = api.call(
                HttpMethod.POST,
                "/api/v1/purchase-requests",
                Map.of("request", Map.of("listingId", listingId, "quantity", "5", "unitCode", "BAG_100KG")),
                otherToken);
        String pendingId = api.body(pending).get("id").asString();
        assertThat(trade.code(trade.open(pendingId, null, offer("5", 25_000), otherToken)))
                .isEqualTo("NEGOTIATION_SOURCE_INVALID");

        // Annonce différente de celle de la demande.
        String otherListing = trade.listing(sellerToken, "10");
        String secondRequest = trade.acceptedRequest(otherListing, otherToken, sellerToken);
        assertThat(trade.code(trade.open(secondRequest, listingId, offer("5", 25_000), otherToken)))
                .isEqualTo("NEGOTIATION_SOURCE_INVALID");

        // Annonce mise en pause après l'acceptation.
        api.call(HttpMethod.POST, "/api/v1/listings/" + otherListing + "/pause", null, sellerToken);
        MvcTestResult paused = trade.open(secondRequest, null, offer("5", 25_000), otherToken);
        assertThat(paused).hasStatus(409);
        assertThat(trade.code(paused)).isEqualTo("LISTING_UNAVAILABLE");
    }

    @Test
    void producersAnswerAnOpenNeedWithTheirOwnListing() {
        MvcTestResult need = api.call(
                HttpMethod.POST,
                "/api/v1/purchase-requests",
                Map.of(
                        "request",
                        Map.of("productCode", "MAIZE", "quantity", "3", "unitCode", "TONNE", "regionCode", "KARA")),
                buyerToken);
        String needId = api.body(need).get("id").asString();

        MvcTestResult opened = trade.open(needId, listingId, offer("30", 24_000), sellerToken);
        assertThat(opened).hasStatus(201);
        assertThat(api.body(opened).get("buyer").get("id").asString())
                .isEqualTo(buyer.getId().toString());
        assertThat(get(api.body(opened).get("id").asString(), buyerToken)
                        .get("yourTurn")
                        .asBoolean())
                .isTrue();

        // Un deuxième producteur peut aussi répondre au même besoin.
        User second = api.newUser("Essi Productrice", RoleCode.PRODUCER);
        String secondToken = api.token(second);
        String secondListing = trade.listing(secondToken, "40");
        assertThat(trade.open(needId, secondListing, offer("30", 23_000), secondToken))
                .hasStatus(201);

        // Sans annonce, avec l'annonce d'un autre, ou d'un autre produit.
        User third = api.newUser("Kodjo Producteur", RoleCode.PRODUCER);
        String thirdToken = api.token(third);
        assertThat(trade.code(trade.open(needId, null, offer("3", 1), thirdToken)))
                .isEqualTo("NEGOTIATION_SOURCE_INVALID");
        assertThat(trade.code(trade.open(needId, listingId, offer("3", 1), thirdToken)))
                .isEqualTo("NEGOTIATION_SOURCE_INVALID");
        jdbc.update(
                "UPDATE listings SET product_id = (SELECT id FROM products WHERE code = 'SOYBEAN') WHERE id = ?::uuid",
                secondListing);
        String thirdListing = trade.listing(thirdToken, "10");
        jdbc.update(
                "UPDATE listings SET product_id = (SELECT id FROM products WHERE code = 'SOYBEAN') WHERE id = ?::uuid",
                thirdListing);
        assertThat(trade.code(trade.open(needId, thirdListing, offer("3", 1), thirdToken)))
                .isEqualTo("NEGOTIATION_SOURCE_INVALID");
    }

    @Test
    void onlyThePartiesSeeANegotiation() {
        String id = api.body(trade.open(requestId, null, offer("20", 23_000), buyerToken))
                .get("id")
                .asString();
        String outsider = api.tokenFor(RoleCode.PRODUCER, RoleCode.BUYER);
        assertThat(api.get(NEGOTIATIONS + "/" + id, outsider)).hasStatus(404);
        assertThat(trade.counter(id, 0, offer("1", 1), outsider)).hasStatus(404);
        assertThat(api.call(HttpMethod.POST, NEGOTIATIONS + "/" + id + "/break", Map.of("version", 0), outsider))
                .hasStatus(404);
        assertThat(api.body(api.get("/api/v1/me/negotiations", outsider)).get("items"))
                .isEmpty();
        // La demande d'un autre n'existe pas pour le tiers.
        MvcTestResult foreign = trade.open(requestId, null, offer("1", 1), outsider);
        assertThat(foreign).hasStatus(404);
        assertThat(trade.code(foreign)).isEqualTo("PURCHASE_REQUEST_NOT_FOUND");

        // Rôle sans la permission.
        String transporter = api.tokenFor(RoleCode.TRANSPORTER);
        assertThat(api.get("/api/v1/me/negotiations", transporter)).hasStatus(403);
        assertThat(trade.open(requestId, null, offer("1", 1), transporter)).hasStatus(403);
        assertThat(api.get(NEGOTIATIONS + "/" + id, null)).hasStatus(401);
    }

    @Test
    void idleNegotiationsExpire() {
        String id = api.body(trade.open(requestId, null, offer("20", 23_000), buyerToken))
                .get("id")
                .asString();
        jdbc.update("UPDATE negotiations SET expires_at = now() - interval '1 minute' WHERE id = ?::uuid", id);

        // Déjà échue avant le passage planifié.
        JsonNode stale = get(id, sellerToken);
        assertThat(stale.get("status").asString()).isEqualTo("EXPIRED");
        assertThat(stale.get("yourTurn").asBoolean()).isFalse();
        assertThat(trade.code(trade.counter(id, stale.get("version").asLong(), offer("20", 24_000), sellerToken)))
                .isEqualTo("NEGOTIATION_STATUS_CONFLICT");

        assertThat(service.expireDueNegotiations()).isGreaterThanOrEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT status FROM negotiations WHERE id = ?::uuid", String.class, id))
                .isEqualTo("EXPIRED");
    }

    @Test
    void validatesOffersAndIsIdempotent() {
        assertThat(trade.open(requestId, null, offer("0", 23_000), buyerToken)).hasStatus(400);
        assertThat(trade.open(requestId, null, offer("20", 0), buyerToken)).hasStatus(400);
        Map<String, Object> past = offer("20", 23_000);
        past.put("deliveryDate", today().minusDays(1).toString());
        assertThat(trade.code(trade.open(requestId, null, past, buyerToken))).isEqualTo("OFFER_INVALID");
        Map<String, Object> longNote = offer("20", 23_000);
        longNote.put("note", "x".repeat(301));
        assertThat(trade.open(requestId, null, longNote, buyerToken)).hasStatus(400);

        String clientId = UUID.randomUUID().toString();
        Map<String, Object> body = new HashMap<>();
        body.put("id", clientId);
        body.put("purchaseRequestId", requestId);
        body.put("offer", offer("20", 23_000));
        Map<String, String> key = Map.of("Idempotency-Key", UUID.randomUUID().toString());
        MvcTestResult first = api.call(HttpMethod.POST, NEGOTIATIONS, body, buyerToken, key);
        MvcTestResult replay = api.call(HttpMethod.POST, NEGOTIATIONS, body, buyerToken, key);
        assertThat(first).hasStatus(201);
        assertThat(replay).hasStatus(201);
        assertThat(api.body(replay).get("id").asString()).isEqualTo(clientId);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM offers WHERE negotiation_id = ?::uuid", Integer.class, clientId))
                .isEqualTo(1);
        MvcTestResult reused = api.call(HttpMethod.POST, NEGOTIATIONS, body, buyerToken);
        assertThat(trade.code(reused)).isEqualTo("NEGOTIATION_ALREADY_EXISTS");
    }
}
