package tg.agriconnect.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static tg.agriconnect.trade.TradeTestSupport.offer;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import tg.agriconnect.IntegrationTest;
import tg.agriconnect.RecordingPushSender;
import tg.agriconnect.UserApiTestSupport;
import tg.agriconnect.identity.domain.RoleCode;
import tg.agriconnect.identity.domain.SessionRevocationReason;
import tg.agriconnect.identity.domain.User;
import tg.agriconnect.identity.domain.UserSession;
import tg.agriconnect.identity.infrastructure.UserRepository;
import tg.agriconnect.identity.infrastructure.UserSessionRepository;
import tg.agriconnect.notification.application.PushDeviceService;
import tg.agriconnect.trade.TradeTestSupport;
import tools.jackson.databind.json.JsonMapper;

/** Notifications push (ADR 0013) : appareil de la session, types retenus, sessions actives seulement. */
@IntegrationTest
class PushApiIntegrationTest {

    static final String DEVICE = "/api/v1/me/push-devices/current";

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JsonMapper json;

    @Autowired
    JwtEncoder jwtEncoder;

    @Autowired
    UserRepository users;

    @Autowired
    UserSessionRepository sessions;

    @Autowired
    RecordingPushSender push;

    @Autowired
    PushDeviceService devices;

    @Autowired
    JdbcTemplate jdbc;

    UserApiTestSupport api;
    TradeTestSupport trade;
    User seller;
    UUID sellerSession;
    String sellerToken;
    String buyerToken;

    @BeforeEach
    void setUp() {
        api = new UserApiTestSupport(mvc, json, jwtEncoder, users);
        trade = new TradeTestSupport(api);
        seller = api.newUser("Koffi Producteur", RoleCode.PRODUCER);
        sellerSession = session(seller);
        sellerToken = api.token(seller, sellerSession);
        User buyer = api.newUser("Afi Acheteuse", RoleCode.BUYER);
        buyerToken = api.token(buyer, session(buyer));
    }

    private UUID session(User user) {
        return sessions.saveAndFlush(
                        UserSession.open(user.getId(), UUID.randomUUID(), "Test", null, null, Instant.now()))
                .getId();
    }

    private static String fcmToken() {
        return "fcm:" + UUID.randomUUID().toString().replace("-", "");
    }

    private void register(String token, String fcmToken) {
        assertThat(api.call(HttpMethod.PUT, DEVICE, Map.of("platform", "ANDROID", "token", fcmToken), token))
                .hasStatus(204);
    }

    private long devicesOf(UUID sessionId) {
        return jdbc.queryForObject("SELECT count(*) FROM push_devices WHERE session_id = ?", Long.class, sessionId);
    }

    /** Demande d'achat acceptée (in-app seulement), puis offre (push) du buyer au seller. */
    private String requestThenOffer() {
        String listingId = trade.listing(sellerToken, "50");
        String requestId = trade.acceptedRequest(listingId, buyerToken, sellerToken);
        return api.body(trade.open(requestId, listingId, offer("5", 25_000), buyerToken))
                .get("id")
                .asString();
    }

    @Test
    void anOfferIsPushedWithAGenericTextButARequestStaysInApp() {
        String fcm = fcmToken();
        register(sellerToken, fcm);

        String negotiationId = requestThenOffer();

        await().atMost(Duration.ofSeconds(10)).until(() -> !push.sentTo(fcm).isEmpty());
        var sent = push.sentTo(fcm);
        assertThat(sent).hasSize(1);
        var message = sent.getFirst().message();
        assertThat(message.title()).isEqualTo("Nouvelle offre");
        assertThat(message.body()).isEqualTo("Afi Acheteuse vous a fait une offre.");
        assertThat(message.data())
                .containsExactlyInAnyOrderEntriesOf(
                        Map.of("type", "OFFER_RECEIVED", "subjectType", "NEGOTIATION", "subjectId", negotiationId));
        assertThat(message.tag()).isEqualTo(negotiationId);
        // Ni prix, ni quantité, ni produit, ni numéro sur l'écran verrouillé.
        assertThat(message.toString()).doesNotContain("25000", "25 000", "MAIZE", "maïs", "+228");
    }

    @Test
    void noPushForARevokedSessionAndItsDeviceIsForgotten() {
        String fcm = fcmToken();
        register(sellerToken, fcm);
        UserSession session = sessions.findById(sellerSession).orElseThrow();
        session.revoke(SessionRevocationReason.LOGOUT, Instant.now());
        sessions.saveAndFlush(session);

        requestThenOffer();

        await().atMost(Duration.ofSeconds(10)).until(() -> devicesOf(sellerSession) == 0);
        assertThat(push.sentTo(fcm)).isEmpty();
    }

    @Test
    void aTokenRejectedByFcmIsForgotten() {
        String fcm = fcmToken();
        register(sellerToken, fcm);
        push.reject(fcm);

        requestThenOffer();

        await().atMost(Duration.ofSeconds(10)).until(() -> devicesOf(sellerSession) == 0);
        assertThat(push.sentTo(fcm)).hasSize(1);
    }

    @Test
    void onlyTheCurrentSessionDeviceCanBeRemoved() {
        String fcm = fcmToken();
        register(sellerToken, fcm);

        // L'autre utilisateur ne retire que son propre appareil (aucun ici).
        assertThat(api.call(HttpMethod.DELETE, DEVICE, null, buyerToken)).hasStatus(204);
        assertThat(devicesOf(sellerSession)).isEqualTo(1);

        assertThat(api.call(HttpMethod.DELETE, DEVICE, null, sellerToken)).hasStatus(204);
        assertThat(devicesOf(sellerSession)).isZero();
        requestThenOffer();
        await().during(Duration.ofSeconds(2))
                .atMost(Duration.ofSeconds(3))
                .until(() -> push.sentTo(fcm).isEmpty());
    }

    @Test
    void aTokenMovesToTheSessionThatRegistersItLast() {
        String fcm = fcmToken();
        register(sellerToken, fcm);
        UUID otherSession = session(seller);
        register(api.token(seller, otherSession), fcm);

        assertThat(devicesOf(sellerSession)).isZero();
        assertThat(devicesOf(otherSession)).isEqualTo(1);

        // Nouveau jeton pour la même session : l'enregistrement est mis à jour, pas dupliqué.
        register(api.token(seller, otherSession), fcmToken());
        assertThat(devicesOf(otherSession)).isEqualTo(1);
    }

    @Test
    void registrationIsValidatedAndAuthenticated() {
        assertThat(api.call(HttpMethod.PUT, DEVICE, Map.of("platform", "ANDROID", "token", fcmToken()), null))
                .hasStatus(401);
        assertThat(api.call(HttpMethod.PUT, DEVICE, Map.of("platform", "IOS", "token", fcmToken()), sellerToken))
                .hasStatus(400);
        assertThat(api.call(HttpMethod.PUT, DEVICE, Map.of("platform", "ANDROID", "token", "a b<script>"), sellerToken))
                .hasStatus(400);
        assertThat(api.call(
                        HttpMethod.PUT, DEVICE, Map.of("platform", "ANDROID", "token", "x".repeat(513)), sellerToken))
                .hasStatus(400);
    }

    @Test
    void devicesSilentForSixtyDaysArePurged() {
        register(sellerToken, fcmToken());
        jdbc.update(
                "UPDATE push_devices SET last_seen_at = now() - interval '61 days' WHERE session_id = ?",
                sellerSession);
        assertThat(devices.purge()).isGreaterThanOrEqualTo(1);
        assertThat(devicesOf(sellerSession)).isZero();
    }
}
