package tg.agriconnect.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static tg.agriconnect.trade.TradeTestSupport.offer;

import java.time.Duration;
import java.util.Map;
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
import tg.agriconnect.trade.TradeTestSupport;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Notifications in-app (ADR 0011) : créées après le commit des actions métier, lues par leur seul destinataire. */
@IntegrationTest
class NotificationApiIntegrationTest {

    static final String NOTIFICATIONS = "/api/v1/me/notifications";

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
    TradeTestSupport trade;
    User seller;
    String sellerToken;
    User buyer;
    String buyerToken;

    @BeforeEach
    void setUp() {
        api = new UserApiTestSupport(mvc, json, jwtEncoder, users);
        trade = new TradeTestSupport(api);
        seller = api.newUser("Koffi Producteur", RoleCode.PRODUCER);
        sellerToken = api.token(seller);
        buyer = api.newUser("Afi Acheteuse", RoleCode.BUYER);
        buyerToken = api.token(buyer);
    }

    private long unread(String token) {
        return api.body(api.get(NOTIFICATIONS + "/unread-count", token))
                .get("count")
                .asLong();
    }

    private JsonNode awaitNotifications(String token, int count) {
        await().atMost(Duration.ofSeconds(10)).until(() -> unread(token) >= count);
        return api.body(api.get(NOTIFICATIONS, token)).get("items");
    }

    @Test
    void partiesAreNotifiedOfRequestsOffersAndOrders() {
        String listingId = trade.listing(sellerToken, "50");
        MvcTestResult created = api.call(
                HttpMethod.POST,
                "/api/v1/purchase-requests",
                Map.of("request", Map.of("listingId", listingId, "quantity", "5", "unitCode", "BAG_100KG")),
                buyerToken);
        String requestId = api.body(created).get("id").asString();

        JsonNode received = awaitNotifications(sellerToken, 1).get(0);
        assertThat(received.get("type").asString()).isEqualTo("PURCHASE_REQUEST_RECEIVED");
        assertThat(received.get("subjectType").asString()).isEqualTo("PURCHASE_REQUEST");
        assertThat(received.get("subjectId").asString()).isEqualTo(requestId);
        assertThat(received.get("productCode").asString()).isEqualTo("MAIZE");
        assertThat(received.get("actorName").asString()).isEqualTo("Afi Acheteuse");
        assertThat(received.toString()).doesNotContain(buyer.getPhoneE164());

        assertThat(api.call(HttpMethod.POST, "/api/v1/purchase-requests/" + requestId + "/accept", null, sellerToken))
                .hasStatus(200);
        assertThat(awaitNotifications(buyerToken, 1).get(0).get("type").asString())
                .isEqualTo("PURCHASE_REQUEST_ACCEPTED");

        MvcTestResult negotiation = trade.open(requestId, listingId, offer("5", 25_000), buyerToken);
        String negotiationId = api.body(negotiation).get("id").asString();
        JsonNode offerReceived = awaitNotifications(sellerToken, 2).get(0);
        assertThat(offerReceived.get("type").asString()).isEqualTo("OFFER_RECEIVED");
        assertThat(offerReceived.get("subjectId").asString()).isEqualTo(negotiationId);
        assertThat(offerReceived.get("subjectType").asString()).isEqualTo("NEGOTIATION");

        // Notification d'un autre : 404 ; destinataire : lue.
        String id = offerReceived.get("id").asString();
        assertThat(api.call(HttpMethod.POST, NOTIFICATIONS + "/" + id + "/read", null, buyerToken))
                .hasStatus(404);
        JsonNode read = api.body(api.call(HttpMethod.POST, NOTIFICATIONS + "/" + id + "/read", null, sellerToken));
        assertThat(read.get("read").asBoolean()).isTrue();
        assertThat(unread(sellerToken)).isEqualTo(1);
        assertThat(api.body(api.get(NOTIFICATIONS + "?unreadOnly=true", sellerToken))
                        .get("items"))
                .hasSize(1);

        assertThat(api.body(api.call(HttpMethod.POST, NOTIFICATIONS + "/read-all", null, sellerToken))
                        .get("count")
                        .asInt())
                .isEqualTo(1);
        assertThat(unread(sellerToken)).isZero();
        assertThat(api.get(NOTIFICATIONS, null)).hasStatus(401);

        // Événements traités : rien ne reste en attente dans le registre.
        await().atMost(Duration.ofSeconds(10))
                .until(() -> jdbc.queryForObject(
                                "SELECT count(*) FROM event_publication WHERE completion_date IS NULL", Long.class)
                        == 0);
    }

    @Test
    void messagesOfAConversationAreGroupedInOneUnreadNotification() {
        String listingId = trade.listing(sellerToken, "50");
        String requestId = api.body(api.call(
                        HttpMethod.POST,
                        "/api/v1/purchase-requests",
                        Map.of("request", Map.of("listingId", listingId, "quantity", "5", "unitCode", "BAG_100KG")),
                        buyerToken))
                .get("id")
                .asString();
        String conversationId = api.body(api.call(
                        HttpMethod.POST, "/api/v1/conversations", Map.of("purchaseRequestId", requestId), buyerToken))
                .get("id")
                .asString();
        String messages = "/api/v1/conversations/" + conversationId + "/messages";
        api.call(HttpMethod.POST, messages, Map.of("body", "Bonjour"), buyerToken);
        await().atMost(Duration.ofSeconds(10)).until(() -> unread(sellerToken) == 2);
        api.call(HttpMethod.POST, messages, Map.of("body", "Êtes-vous disponible ?"), buyerToken);

        await().atMost(Duration.ofSeconds(10)).until(() -> {
            JsonNode items = api.body(api.get(NOTIFICATIONS, sellerToken)).get("items");
            return items.get(0).get("occurrences").asInt() == 2;
        });
        JsonNode items = api.body(api.get(NOTIFICATIONS, sellerToken)).get("items");
        assertThat(items).hasSize(2);
        assertThat(items.get(0).get("type").asString()).isEqualTo("MESSAGE_RECEIVED");
        assertThat(items.get(0).get("subjectId").asString()).isEqualTo(conversationId);
        assertThat(items.get(0).toString()).doesNotContain("Bonjour");
        assertThat(unread(buyerToken)).isZero();
    }
}
