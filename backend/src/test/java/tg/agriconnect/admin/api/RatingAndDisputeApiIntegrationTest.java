package tg.agriconnect.admin.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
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
import tg.agriconnect.moderation.application.RatingService;
import tg.agriconnect.trade.TradeTestSupport;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Évaluations à l'aveugle et litiges (ADR 0012, décisions 5 et 6). */
@IntegrationTest
class RatingAndDisputeApiIntegrationTest {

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
    RatingService ratingService;

    UserApiTestSupport api;
    AdminApiTestSupport admin;
    TradeTestSupport trade;
    User seller;
    String sellerToken;
    User buyer;
    String buyerToken;
    String listingId;

    @BeforeEach
    void setUp() {
        api = new UserApiTestSupport(mvc, json, jwtEncoder, users);
        admin = new AdminApiTestSupport(mvc, json, jwtEncoder, users);
        trade = new TradeTestSupport(api);
        seller = api.newUser("Koffi Vendeur", RoleCode.PRODUCER);
        sellerToken = api.token(seller);
        buyer = api.newUser("Afi Acheteuse", RoleCode.BUYER);
        buyerToken = api.token(buyer);
        listingId = trade.listing(sellerToken, "50");
    }

    private MvcTestResult rate(String orderId, int stars, String comment, String token) {
        return api.call(
                HttpMethod.POST,
                "/api/v1/orders/" + orderId + "/rating",
                comment == null ? Map.of("stars", stars) : Map.of("stars", stars, "comment", comment),
                token);
    }

    private JsonNode ratings(String orderId, String token) {
        return api.body(api.get("/api/v1/orders/" + orderId + "/ratings", token));
    }

    private String code(MvcTestResult result) {
        return api.body(result).get("code").asString();
    }

    private long notifications(UUID recipient, String type) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM notifications WHERE recipient_id = ? AND type = ?", Long.class, recipient, type);
    }

    @Test
    void ratingsStayHiddenUntilBothPartiesHaveRated() {
        JsonNode pending = trade.confirmedOrder(listingId, buyerToken, sellerToken);
        assertThat(code(rate(pending.get("id").asString(), 5, null, buyerToken)))
                .isEqualTo("RATING_NOT_ALLOWED");

        String orderId = trade.completedOrder(listingId, buyerToken, sellerToken)
                .get("id")
                .asString();
        assertThat(ratings(orderId, buyerToken).get("canRate").asBoolean()).isTrue();
        assertThat(rate(orderId, 6, null, buyerToken)).hasStatus(400);
        assertThat(rate(orderId, 4, null, api.tokenFor(RoleCode.BUYER))).hasStatus(404);

        MvcTestResult first = rate(orderId, 4, "  Maïs sec, livré à l'heure  ", buyerToken);
        assertThat(first).hasStatus(201);
        assertThat(api.body(first).get("mine").get("stars").asInt()).isEqualTo(4);
        assertThat(api.body(first).get("canRate").asBoolean()).isFalse();
        assertThat(code(rate(orderId, 5, null, buyerToken))).isEqualTo("RATING_ALREADY_EXISTS");
        // À l'aveugle : le vendeur ne voit pas encore la note reçue, ni le profil public.
        assertThat(ratings(orderId, sellerToken).get("theirs").isNull()).isTrue();
        assertThat(api.body(api.get("/api/v1/users/" + seller.getId() + "/ratings", null))
                        .get("count")
                        .asLong())
                .isZero();
        await().atMost(Duration.ofSeconds(10)).until(() -> notifications(seller.getId(), "RATING_RECEIVED") == 1);

        assertThat(rate(orderId, 2, "Paiement tardif", sellerToken)).hasStatus(201);
        JsonNode sellerView = ratings(orderId, sellerToken);
        assertThat(sellerView.get("theirs").get("stars").asInt()).isEqualTo(4);
        assertThat(sellerView.get("theirs").get("comment").asString()).isEqualTo("Maïs sec, livré à l'heure");
        assertThat(ratings(orderId, buyerToken).get("theirs").get("stars").asInt())
                .isEqualTo(2);

        JsonNode profile = api.body(api.get("/api/v1/users/" + seller.getId() + "/ratings", null));
        assertThat(profile.get("count").asLong()).isEqualTo(1);
        assertThat(profile.get("average").decimalValue()).isEqualByComparingTo("4.0");
        assertThat(profile.get("page").get("items").get(0).get("raterName").asString())
                .isEqualTo("Afi Acheteuse");
        await().atMost(Duration.ofSeconds(10)).until(() -> notifications(buyer.getId(), "RATING_PUBLISHED") == 1);
    }

    @Test
    void aSingleRatingIsPublishedAfterFourteenDays() {
        String orderId = trade.completedOrder(listingId, buyerToken, sellerToken)
                .get("id")
                .asString();
        assertThat(rate(orderId, 5, null, sellerToken)).hasStatus(201);
        jdbc.update("UPDATE ratings SET order_ended_at = now() - interval '15 days' WHERE order_id = ?::uuid", orderId);
        jdbc.update(
                "UPDATE order_status_history SET changed_at = now() - interval '15 days'"
                        + " WHERE order_id = ?::uuid AND status = 'COMPLETED'",
                orderId);
        ratingService.publishDue();
        assertThat(ratings(orderId, buyerToken).get("theirs").get("stars").asInt())
                .isEqualTo(5);
        // Délai écoulé : l'acheteur ne peut plus évaluer.
        assertThat(ratings(orderId, buyerToken).get("canRate").asBoolean()).isFalse();
        assertThat(code(rate(orderId, 1, null, buyerToken))).isEqualTo("RATING_NOT_ALLOWED");
    }

    @Test
    void disputeIsOpenedByAPartyAndClosedBySupport() {
        JsonNode order = trade.confirmedOrder(listingId, buyerToken, sellerToken);
        String orderId = order.get("id").asString();
        String disputes = "/api/v1/orders/" + orderId + "/disputes";
        assertThat(api.call(HttpMethod.POST, disputes, Map.of("description", "court"), buyerToken))
                .hasStatus(400);
        assertThat(api.call(
                        HttpMethod.POST,
                        disputes,
                        Map.of("description", "Livraison jamais faite"),
                        api.tokenFor(RoleCode.BUYER)))
                .hasStatus(404);
        MvcTestResult opened = api.call(
                HttpMethod.POST, disputes, Map.of("description", "Livraison promise lundi, rien reçu"), buyerToken);
        assertThat(opened).hasStatus(201);
        String id = api.body(opened).get("id").asString();
        assertThat(api.body(opened).get("mine").asBoolean()).isTrue();
        assertThat(code(api.call(
                        HttpMethod.POST, disputes, Map.of("description", "Deuxième litige ouvert"), sellerToken)))
                .isEqualTo("DISPUTE_ALREADY_OPEN");
        // L'autre partie le voit et est notifiée ; un tiers non.
        JsonNode theirs = api.body(api.get("/api/v1/me/disputes", sellerToken)).get("items");
        assertThat(theirs).hasSize(1);
        assertThat(theirs.get(0).get("mine").asBoolean()).isFalse();
        assertThat(code(api.get("/api/v1/disputes/" + id, api.tokenFor(RoleCode.PRODUCER))))
                .isEqualTo("DISPUTE_NOT_FOUND");
        await().atMost(Duration.ofSeconds(10)).until(() -> notifications(seller.getId(), "DISPUTE_OPENED") == 1);

        User supportUser = admin.newInternal(RoleCode.SUPPORT);
        String support = admin.adminToken(supportUser);
        assertThat(admin.get("/api/v1/admin/disputes", admin.adminToken(RoleCode.MODERATOR)))
                .hasStatus(403);
        JsonNode detail = admin.body(admin.get("/api/v1/admin/disputes/" + id, support));
        assertThat(detail.get("order").get("totalXof").asLong()).isEqualTo(115_000);
        assertThat(detail.get("dispute").get("against").get("displayName").asString())
                .isEqualTo("Koffi Vendeur");
        MvcTestResult closed = admin.call(
                HttpMethod.POST,
                "/api/v1/admin/disputes/" + id + "/resolution",
                Map.of("conclusion", "Livraison reprogrammée d'un commun accord"),
                support);
        assertThat(closed).hasStatusOk();
        assertThat(admin.body(closed).get("dispute").get("status").asString()).isEqualTo("RESOLVED");
        assertThat(admin.call(
                        HttpMethod.POST,
                        "/api/v1/admin/disputes/" + id + "/rejection",
                        Map.of("conclusion", "Trop tard"),
                        support))
                .hasStatus(409);
        assertThat(api.body(api.get("/api/v1/disputes/" + id, buyerToken))
                        .get("conclusion")
                        .asString())
                .isEqualTo("Livraison reprogrammée d'un commun accord");
        await().atMost(Duration.ofSeconds(10)).until(() -> notifications(buyer.getId(), "DISPUTE_CLOSED") == 1);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM audit_logs WHERE action = 'DISPUTE_RESOLVED' AND target_id = ?::uuid",
                        Long.class,
                        id))
                .isEqualTo(1);
        Map<String, Object> audit = AdminApiTestSupport.lastAudit(jdbc, "DISPUTE_RESOLVED", id);
        assertThat(audit.get("actor")).isEqualTo(supportUser.getId());
        assertThat(audit.get("ip")).isEqualTo(admin.clientIp());
        assertThat((String) audit.get("after"))
                .contains("RESOLVED")
                .contains("Livraison reprogrammée d'un commun accord");

        // Commande annulée : pas de litige.
        JsonNode other = trade.confirmedOrder(listingId, buyerToken, sellerToken);
        trade.orderAction(other, "cancel", buyerToken);
        assertThat(code(api.call(
                        HttpMethod.POST,
                        "/api/v1/orders/" + other.get("id").asString() + "/disputes",
                        Map.of("description", "Annulation abusive du vendeur"),
                        buyerToken)))
                .isEqualTo("DISPUTE_NOT_ALLOWED");
    }
}
