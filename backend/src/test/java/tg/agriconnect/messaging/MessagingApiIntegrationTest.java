package tg.agriconnect.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static tg.agriconnect.trade.TradeTestSupport.offer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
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

/** Messagerie (ADR 0011) : conversations d'une demande d'achat, messages, lecture, droits. */
@IntegrationTest
class MessagingApiIntegrationTest {

    static final String CONVERSATIONS = "/api/v1/conversations";

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JsonMapper json;

    @Autowired
    JwtEncoder jwtEncoder;

    @Autowired
    UserRepository users;

    UserApiTestSupport api;
    TradeTestSupport trade;
    User seller;
    String sellerToken;
    User buyer;
    String buyerToken;
    String listingId;

    @BeforeEach
    void setUp() {
        api = new UserApiTestSupport(mvc, json, jwtEncoder, users);
        trade = new TradeTestSupport(api);
        seller = api.newUser("Koffi Producteur", RoleCode.PRODUCER);
        sellerToken = api.token(seller);
        buyer = api.newUser("Afi Acheteuse", RoleCode.BUYER);
        buyerToken = api.token(buyer);
        listingId = trade.listing(sellerToken, "50");
    }

    private MvcTestResult open(String requestId, String sellerId, String token) {
        Map<String, Object> body = new HashMap<>();
        body.put("purchaseRequestId", requestId);
        if (sellerId != null) {
            body.put("sellerId", sellerId);
        }
        return api.call(HttpMethod.POST, CONVERSATIONS, body, token);
    }

    private MvcTestResult send(String conversationId, String text, String token, Map<String, String> headers) {
        return api.call(
                HttpMethod.POST,
                CONVERSATIONS + "/" + conversationId + "/messages",
                Map.of("body", text),
                token,
                headers);
    }

    private String pendingRequest() {
        MvcTestResult created = api.call(
                HttpMethod.POST,
                "/api/v1/purchase-requests",
                Map.of("request", Map.of("listingId", listingId, "quantity", "5", "unitCode", "BAG_100KG")),
                buyerToken);
        assertThat(created).hasStatus(201);
        return api.body(created).get("id").asString();
    }

    private JsonNode mine(String token) {
        return api.body(api.get("/api/v1/me/conversations", token)).get("items");
    }

    @Test
    void buyerAndSellerExchangeMessagesWithReadReceipts() {
        String requestId = pendingRequest();
        MvcTestResult opened = open(requestId, null, buyerToken);
        assertThat(opened).hasStatus(201);
        String id = api.body(opened).get("id").asString();
        assertThat(api.body(opened).get("viewerRole").asString()).isEqualTo("BUYER");
        // L'autre partie retrouve la même conversation.
        MvcTestResult again = open(requestId, null, sellerToken);
        assertThat(again).hasStatus(200);
        assertThat(api.body(again).get("id").asString()).isEqualTo(id);

        Map<String, String> key = Map.of("Idempotency-Key", UUID.randomUUID().toString());
        MvcTestResult sent = send(id, "  Bonjour, le maïs est-il sec ?  ", buyerToken, key);
        assertThat(sent).hasStatus(201);
        assertThat(api.body(sent).get("body").asString()).isEqualTo("Bonjour, le maïs est-il sec ?");
        assertThat(api.body(sent).get("mine").asBoolean()).isTrue();
        MvcTestResult replay = send(id, "  Bonjour, le maïs est-il sec ?  ", buyerToken, key);
        assertThat(api.body(replay).get("id").asString())
                .isEqualTo(api.body(sent).get("id").asString());

        JsonNode sellerList = mine(sellerToken);
        assertThat(sellerList).hasSize(1);
        assertThat(sellerList.get(0).get("unreadCount").asLong()).isEqualTo(1);
        assertThat(sellerList.get(0).get("lastMessage").get("author").asString())
                .isEqualTo("BUYER");
        assertThat(sellerList.get(0).get("buyer").get("displayName").asString()).isEqualTo("Afi Acheteuse");
        assertThat(sellerList.toString()).doesNotContain(buyer.getPhoneE164());
        assertThat(mine(buyerToken).get(0).get("unreadCount").asLong()).isZero();

        assertThat(api.call(HttpMethod.POST, CONVERSATIONS + "/" + id + "/read", null, sellerToken))
                .hasStatus(204);
        assertThat(mine(sellerToken).get(0).get("unreadCount").asLong()).isZero();
        JsonNode buyerView = api.body(api.get(CONVERSATIONS + "/" + id, buyerToken));
        assertThat(buyerView.get("otherLastReadAt").isNull()).isFalse();

        send(id, "Oui, 13 % d'humidité.", sellerToken, Map.of());
        JsonNode page = api.body(api.get(CONVERSATIONS + "/" + id + "/messages", buyerToken));
        assertThat(page.get("totalElements").asLong()).isEqualTo(2);
        assertThat(page.get("items").get(0).get("author").asString()).isEqualTo("SELLER");
        assertThat(page.get("items").get(0).get("mine").asBoolean()).isFalse();
        assertThat(mine(buyerToken).get(0).get("unreadCount").asLong()).isEqualTo(1);

        // Suppression : par l'auteur seulement ; le texte disparaît.
        String buyerMessage = api.body(sent).get("id").asString();
        MvcTestResult foreignDelete =
                api.call(HttpMethod.DELETE, "/api/v1/messages/" + buyerMessage, null, sellerToken);
        assertThat(foreignDelete).hasStatus(403);
        assertThat(api.body(foreignDelete).get("code").asString()).isEqualTo("MESSAGE_NOT_ALLOWED");
        JsonNode deleted = api.body(api.call(HttpMethod.DELETE, "/api/v1/messages/" + buyerMessage, null, buyerToken));
        assertThat(deleted.get("deleted").asBoolean()).isTrue();
        assertThat(deleted.has("body") && !deleted.get("body").isNull()).isFalse();
        JsonNode afterDelete = api.body(api.get(CONVERSATIONS + "/" + id + "/messages", sellerToken));
        assertThat(afterDelete.toString()).doesNotContain("humidité est").doesNotContain("le maïs est-il sec");
    }

    @Test
    void onlyParticipantsSeeAConversation() {
        String requestId = pendingRequest();
        String id = api.body(open(requestId, null, buyerToken)).get("id").asString();
        String message =
                api.body(send(id, "Bonjour", buyerToken, Map.of())).get("id").asString();

        String outsider = api.tokenFor(RoleCode.PRODUCER, RoleCode.BUYER);
        assertThat(api.get(CONVERSATIONS + "/" + id, outsider)).hasStatus(404);
        assertThat(api.get(CONVERSATIONS + "/" + id + "/messages", outsider)).hasStatus(404);
        assertThat(send(id, "Spam", outsider, Map.of())).hasStatus(404);
        assertThat(api.call(HttpMethod.POST, CONVERSATIONS + "/" + id + "/read", null, outsider))
                .hasStatus(404);
        assertThat(api.call(HttpMethod.DELETE, "/api/v1/messages/" + message, null, outsider))
                .hasStatus(404);
        assertThat(mine(outsider)).isEmpty();
        MvcTestResult foreignRequest = open(requestId, null, outsider);
        assertThat(foreignRequest).hasStatus(404);
        assertThat(api.body(foreignRequest).get("code").asString()).isEqualTo("PURCHASE_REQUEST_NOT_FOUND");

        String transporter = api.tokenFor(RoleCode.TRANSPORTER);
        assertThat(api.get("/api/v1/me/conversations", transporter)).hasStatus(403);
        assertThat(open(requestId, null, transporter)).hasStatus(403);
        assertThat(api.get(CONVERSATIONS + "/" + id, null)).hasStatus(401);

        assertThat(send(id, "   ", buyerToken, Map.of())).hasStatus(400);
        assertThat(send(id, "x".repeat(1001), buyerToken, Map.of())).hasStatus(400);
    }

    @Test
    void openNeedsOnlyConnectTheBuyerWithProducersWhoMadeAProposal() {
        MvcTestResult need = api.call(
                HttpMethod.POST,
                "/api/v1/purchase-requests",
                Map.of(
                        "request",
                        Map.of("productCode", "MAIZE", "quantity", "3", "unitCode", "TONNE", "regionCode", "KARA")),
                buyerToken);
        String needId = api.body(need).get("id").asString();

        MvcTestResult tooEarly = open(needId, null, sellerToken);
        assertThat(tooEarly).hasStatus(409);
        assertThat(api.body(tooEarly).get("code").asString()).isEqualTo("CONVERSATION_SOURCE_INVALID");

        assertThat(trade.open(needId, listingId, offer("30", 24_000), sellerToken))
                .hasStatus(201);
        MvcTestResult opened = open(needId, null, sellerToken);
        assertThat(opened).hasStatus(201);
        String id = api.body(opened).get("id").asString();

        // L'acheteur doit désigner le producteur.
        assertThat(api.body(open(needId, null, buyerToken)).get("code").asString())
                .isEqualTo("CONVERSATION_SOURCE_INVALID");
        MvcTestResult buyerSide = open(needId, seller.getId().toString(), buyerToken);
        assertThat(buyerSide).hasStatus(200);
        assertThat(api.body(buyerSide).get("id").asString()).isEqualTo(id);

        User other = api.newUser("Essi Productrice", RoleCode.PRODUCER);
        assertThat(api.body(open(needId, other.getId().toString(), buyerToken))
                        .get("code")
                        .asString())
                .isEqualTo("CONVERSATION_SOURCE_INVALID");
        JsonNode filtered = api.body(api.get("/api/v1/me/conversations?purchaseRequestId=" + needId, buyerToken));
        assertThat(filtered.get("items")).hasSize(1);
    }
}
