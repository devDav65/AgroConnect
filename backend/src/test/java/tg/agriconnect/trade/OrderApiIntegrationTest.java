package tg.agriconnect.trade;

import static org.assertj.core.api.Assertions.assertThat;
import static tg.agriconnect.trade.TradeTestSupport.NEGOTIATIONS;
import static tg.agriconnect.trade.TradeTestSupport.ORDERS;
import static tg.agriconnect.trade.TradeTestSupport.offer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Commandes (ADR 0010) : acceptation, réservation du stock, suivi, paiement déclaré, annulation. */
@IntegrationTest
class OrderApiIntegrationTest {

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
    String buyerToken;
    String listingId;

    @BeforeEach
    void setUp() {
        api = new UserApiTestSupport(mvc, json, jwtEncoder, users);
        trade = new TradeTestSupport(api);
        seller = api.newUser("Koffi Producteur", RoleCode.PRODUCER);
        sellerToken = api.token(seller);
        buyerToken = api.token(api.newUser("Afi Acheteuse", RoleCode.BUYER));
        listingId = trade.listing(sellerToken, "50");
    }

    /** Négociation ouverte par l'acheteur avec une offre ; renvoie la négociation. */
    private JsonNode negotiation(String buyer, String quantity, long price) {
        String request = trade.acceptedRequest(listingId, buyer, sellerToken);
        MvcTestResult opened = trade.open(request, null, offer(quantity, price), buyer);
        assertThat(opened).hasStatus(201);
        return api.body(opened);
    }

    private MvcTestResult accept(JsonNode negotiation, String token) {
        return api.call(
                HttpMethod.POST,
                NEGOTIATIONS + "/" + negotiation.get("id").asString() + "/accept",
                Map.of(
                        "offerId",
                        negotiation.get("lastOffer").get("id").asString(),
                        "version",
                        negotiation.get("version").asLong()),
                token);
    }

    private MvcTestResult act(JsonNode order, String action, String token) {
        return api.call(
                HttpMethod.POST,
                ORDERS + "/" + order.get("id").asString() + "/" + action,
                Map.of("version", order.get("version").asLong()),
                token);
    }

    private JsonNode listing() {
        return api.body(api.get("/api/v1/listings/" + listingId, sellerToken));
    }

    @Test
    void acceptedOfferBecomesAnOrderThatIsDeliveredPaidAndCompleted() {
        JsonNode negotiation = negotiation(buyerToken, "20", 23_000);

        // On n'accepte pas sa propre offre, ni une offre dépassée.
        assertThat(trade.code(accept(negotiation, buyerToken))).isEqualTo("NEGOTIATION_NOT_YOUR_TURN");

        MvcTestResult created = accept(negotiation, sellerToken);
        assertThat(created).hasStatus(201);
        JsonNode order = api.body(created);
        assertThat(order.get("status").asString()).isEqualTo("CONFIRMED");
        assertThat(order.get("paymentStatus").asString()).isEqualTo("NONE");
        assertThat(order.get("quantity").asString()).isEqualTo("20.000");
        assertThat(order.get("unitPriceXof").asLong()).isEqualTo(23_000);
        assertThat(order.get("totalXof").asLong()).isEqualTo(460_000);
        assertThat(order.get("viewerRole").asString()).isEqualTo("SELLER");
        assertThat(order.get("history").get(0).get("event").asString()).isEqualTo("CONFIRMED");
        assertThat(order.get("history").get(0).get("by").asString()).isEqualTo("SELLER");

        // Stock réservé ; négociation conclue et reliée à la commande.
        assertThat(listing().get("quantity").asString()).isEqualTo("30.000");
        assertThat(listing().get("quantityBaseKg").asString()).isEqualTo("3000.000");
        JsonNode agreed =
                api.body(api.get(NEGOTIATIONS + "/" + negotiation.get("id").asString(), buyerToken));
        assertThat(agreed.get("status").asString()).isEqualTo("AGREED");
        assertThat(agreed.get("orderId").asString()).isEqualTo(order.get("id").asString());
        assertThat(accept(agreed, sellerToken)).hasStatus(409);

        order = api.body(act(order, "declare-payment", buyerToken));
        assertThat(order.get("paymentStatus").asString()).isEqualTo("DECLARED");
        order = api.body(act(order, "deliver", sellerToken));
        assertThat(order.get("status").asString()).isEqualTo("DELIVERED");
        assertThat(trade.code(api.call(
                        HttpMethod.POST,
                        ORDERS + "/" + order.get("id").asString() + "/cancel",
                        Map.of(
                                "reason",
                                "Trop tard",
                                "version",
                                order.get("version").asLong()),
                        buyerToken)))
                .isEqualTo("ORDER_STATUS_CONFLICT");
        order = api.body(act(order, "receive", buyerToken));
        assertThat(order.get("status").asString()).isEqualTo("RECEIVED");
        order = api.body(act(order, "confirm-payment", sellerToken));
        assertThat(order.get("status").asString()).isEqualTo("COMPLETED");
        assertThat(order.get("paymentStatus").asString()).isEqualTo("CONFIRMED");

        List<String> events = new ArrayList<>();
        order.get("history").forEach(step -> events.add(step.get("event").asString()));
        assertThat(events)
                .containsExactly("CONFIRMED", "PAYMENT_DECLARED", "DELIVERED", "RECEIVED", "PAYMENT_CONFIRMED");

        JsonNode sold = api.body(api.get("/api/v1/me/orders?side=SELLER", sellerToken));
        assertThat(sold.get("items")).hasSize(1);
        assertThat(sold.get("items").get(0).get("history")).isEmpty();
        assertThat(api.body(api.get("/api/v1/me/orders", buyerToken))
                        .get("totalElements")
                        .asLong())
                .isEqualTo(1);
        assertThat(api.body(api.get("/api/v1/me/orders?side=SELLER", buyerToken))
                        .get("items"))
                .isEmpty();
    }

    @Test
    void eachPartyOnlyDoesItsOwnPart() {
        JsonNode order = api.body(accept(negotiation(buyerToken, "5", 25_000), sellerToken));
        String id = order.get("id").asString();

        MvcTestResult buyerDelivers = act(order, "deliver", buyerToken);
        assertThat(buyerDelivers).hasStatus(403);
        assertThat(trade.code(buyerDelivers)).isEqualTo("ORDER_NOT_ALLOWED");
        assertThat(trade.code(act(order, "declare-payment", sellerToken))).isEqualTo("ORDER_NOT_ALLOWED");
        assertThat(trade.code(act(order, "confirm-payment", sellerToken))).isEqualTo("ORDER_STATUS_CONFLICT");
        assertThat(trade.code(act(order, "receive", buyerToken))).isEqualTo("ORDER_STATUS_CONFLICT");

        String outsider = api.tokenFor(RoleCode.PRODUCER, RoleCode.BUYER);
        assertThat(api.get(ORDERS + "/" + id, outsider)).hasStatus(404);
        assertThat(act(order, "deliver", outsider)).hasStatus(404);
        assertThat(api.get(ORDERS + "/" + id, api.tokenFor(RoleCode.TRANSPORTER)))
                .hasStatus(403);
        assertThat(api.get(ORDERS + "/" + id, null)).hasStatus(401);

        JsonNode delivered = api.body(act(order, "deliver", sellerToken));
        // Version périmée.
        assertThat(trade.code(act(order, "receive", buyerToken))).isEqualTo("CONFLICT");
        assertThat(act(delivered, "receive", buyerToken)).hasStatusOk();

        assertThat(api.call(
                        HttpMethod.POST,
                        ORDERS + "/" + id + "/cancel",
                        Map.of("reason", " ", "version", 0),
                        buyerToken))
                .hasStatus(400);
    }

    @Test
    void stockIsReservedReleasedAndNeverOversold() {
        JsonNode first = negotiation(buyerToken, "30", 24_000);
        String secondBuyer = api.token(api.newUser("Yao Acheteur", RoleCode.BUYER));
        JsonNode second = negotiation(secondBuyer, "30", 24_000);

        JsonNode firstOrder = api.body(accept(first, sellerToken));
        MvcTestResult tooMuch = accept(second, sellerToken);
        assertThat(tooMuch).hasStatus(409);
        assertThat(trade.code(tooMuch)).isEqualTo("STOCK_INSUFFICIENT");
        // Rien n'a été conclu : la négociation reste ouverte.
        JsonNode stillOpen =
                api.body(api.get(NEGOTIATIONS + "/" + second.get("id").asString(), secondBuyer));
        assertThat(stillOpen.get("status").asString()).isEqualTo("OPEN");

        // Le vendeur propose les 20 restants ; l'acheteur accepte : annonce épuisée.
        MvcTestResult countered = trade.counter(
                second.get("id").asString(), stillOpen.get("version").asLong(), offer("20", 24_500), sellerToken);
        JsonNode secondOrder = api.body(accept(api.body(countered), secondBuyer));
        assertThat(secondOrder.get("totalXof").asLong()).isEqualTo(490_000);
        JsonNode soldOut = listing();
        assertThat(soldOut.get("status").asString()).isEqualTo("CLOSED");
        assertThat(soldOut.get("quantity").asString()).isEqualTo("0.000");
        assertThat(api.get("/api/v1/listings/" + listingId, null)).hasStatus(404);

        // Annulation : la quantité revient et l'annonce est republiée.
        MvcTestResult cancelled = api.call(
                HttpMethod.POST,
                ORDERS + "/" + secondOrder.get("id").asString() + "/cancel",
                Map.of(
                        "reason",
                        "Camion en panne",
                        "version",
                        secondOrder.get("version").asLong()),
                secondBuyer);
        JsonNode cancelledOrder = api.body(cancelled);
        assertThat(cancelledOrder.get("status").asString()).isEqualTo("CANCELLED");
        assertThat(cancelledOrder.get("cancelReason").asString()).isEqualTo("Camion en panne");
        assertThat(cancelledOrder.get("cancelledBy").asString()).isEqualTo("BUYER");
        JsonNode republished = listing();
        assertThat(republished.get("status").asString()).isEqualTo("PUBLISHED");
        assertThat(republished.get("quantity").asString()).isEqualTo("20.000");
        assertThat(api.get("/api/v1/listings/" + listingId, null)).hasStatusOk();

        api.call(
                HttpMethod.POST,
                ORDERS + "/" + firstOrder.get("id").asString() + "/cancel",
                Map.of(
                        "reason",
                        "Plus besoin",
                        "version",
                        firstOrder.get("version").asLong()),
                sellerToken);
        assertThat(listing().get("quantity").asString()).isEqualTo("50.000");
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM listing_status_history WHERE listing_id = ?::uuid AND changed_by IS NOT NULL",
                        Integer.class,
                        listingId))
                .isEqualTo(3);
    }

    @Test
    void concurrentAcceptancesNeverOversell() throws Exception {
        String smallListing = trade.listing(sellerToken, "30");
        List<JsonNode> negotiations = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            String buyer = api.token(api.newUser("Acheteur " + i, RoleCode.BUYER));
            String request = trade.acceptedRequest(smallListing, buyer, sellerToken);
            negotiations.add(api.body(trade.open(request, null, offer("20", 24_000), buyer)));
        }
        List<Integer> statuses = runTogether(negotiations.stream()
                .<Callable<Integer>>map(
                        n -> () -> accept(n, sellerToken).getResponse().getStatus())
                .toList());
        assertThat(statuses).containsExactlyInAnyOrder(201, 409);
        assertThat(api.body(api.get("/api/v1/listings/" + smallListing, sellerToken))
                        .get("quantity")
                        .asString())
                .isEqualTo("10.000");

        // Double acceptation de la même offre : une seule commande.
        JsonNode same = negotiation(buyerToken, "1", 25_000);
        List<Integer> twice = runTogether(List.of(
                () -> accept(same, sellerToken).getResponse().getStatus(),
                () -> accept(same, sellerToken).getResponse().getStatus()));
        assertThat(twice).containsExactlyInAnyOrder(201, 409);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM orders WHERE negotiation_id = ?::uuid",
                        Integer.class,
                        same.get("id").asString()))
                .isEqualTo(1);
    }

    private static List<Integer> runTogether(List<Callable<Integer>> tasks) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(tasks.size())) {
            List<Future<Integer>> futures = new ArrayList<>();
            for (Callable<Integer> task : tasks) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return task.call();
                }));
            }
            start.countDown();
            List<Integer> results = new ArrayList<>();
            for (Future<Integer> future : futures) {
                results.add(future.get());
            }
            return results;
        }
    }
}
