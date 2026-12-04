package tg.agriconnect.admin.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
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
import tg.agriconnect.trade.TradeTestSupport;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Signalements et modération (ADR 0012) : annonce retirée, message masqué, compte suspendu. */
@IntegrationTest
class ReportApiIntegrationTest {

    static final String REPORTS = "/api/v1/reports";
    static final String ADMIN = "/api/v1/admin/reports";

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
    AdminApiTestSupport admin;
    TradeTestSupport trade;
    User seller;
    String sellerToken;
    User buyer;
    String buyerToken;
    User moderatorUser;
    String moderator;

    @BeforeEach
    void setUp() {
        api = new UserApiTestSupport(mvc, json, jwtEncoder, users);
        admin = new AdminApiTestSupport(mvc, json, jwtEncoder, users);
        trade = new TradeTestSupport(api);
        seller = api.newUser("Koffi Vendeur", RoleCode.PRODUCER);
        sellerToken = api.token(seller);
        buyer = api.newUser("Afi Acheteuse", RoleCode.BUYER);
        buyerToken = api.token(buyer);
        moderatorUser = admin.newInternal(RoleCode.MODERATOR);
        moderator = admin.adminToken(moderatorUser);
    }

    private MvcTestResult report(String type, String targetId, String reason, String token) {
        Map<String, Object> body = new HashMap<>();
        body.put("targetType", type);
        body.put("targetId", targetId);
        body.put("reason", reason);
        body.put("comment", "  Prix anormal, demande un acompte  ");
        return api.call(HttpMethod.POST, REPORTS, body, token);
    }

    private String reported(String type, String targetId, String token) {
        MvcTestResult result = report(type, targetId, "FRAUD", token);
        assertThat(result).hasStatus(201);
        return api.body(result).get("id").asString();
    }

    private String code(MvcTestResult result) {
        return api.body(result).get("code").asString();
    }

    private MvcTestResult act(String id, String action, Map<String, ?> body) {
        return admin.call(HttpMethod.POST, ADMIN + "/" + id + "/" + action, body, moderator);
    }

    private long audits(String action, String reportId) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM audit_logs WHERE action = ? AND target_id = ?::uuid",
                Long.class,
                action,
                reportId);
    }

    @Test
    void reportedListingIsRemovedAndTheSellerNotified() {
        String listingId = trade.listing(sellerToken, "50");
        assertThat(code(report("LISTING", listingId, "FRAUD", sellerToken))).isEqualTo("REPORT_TARGET_INVALID");
        assertThat(code(report("LISTING", UUID.randomUUID().toString(), "FRAUD", buyerToken)))
                .isEqualTo("LISTING_NOT_FOUND");
        String first = reported("LISTING", listingId, buyerToken);
        MvcTestResult duplicate = report("LISTING", listingId, "SPAM", buyerToken);
        assertThat(duplicate).hasStatus(409);
        assertThat(code(duplicate)).isEqualTo("REPORT_ALREADY_EXISTS");
        String second = reported("LISTING", listingId, api.tokenFor(RoleCode.BUYER));

        JsonNode queue = admin.body(admin.get(ADMIN + "?status=OPEN&targetType=LISTING&size=100", moderator));
        assertThat(queue.get("items").toString()).contains(first).contains(second);
        JsonNode detail = admin.body(admin.get(ADMIN + "/" + first, moderator));
        assertThat(detail.get("comment").asString()).isEqualTo("Prix anormal, demande un acompte");
        assertThat(detail.get("reportedUser").get("displayName").asString()).isEqualTo("Koffi Vendeur");
        assertThat(detail.get("content").get("status").asString()).isEqualTo("PUBLISHED");
        assertThat(detail.get("openReportsOnTarget").asLong()).isEqualTo(2);

        assertThat(code(act(first, "message-hiding", Map.of("reason", "Sans rapport"))))
                .isEqualTo("REPORT_ACTION_INVALID");
        MvcTestResult removed = act(first, "listing-removal", Map.of("reason", "Arnaque à l'acompte"));
        assertThat(removed).hasStatusOk();
        assertThat(admin.body(removed).get("resolution").asString()).isEqualTo("LISTING_REMOVED");
        // Les deux signalements du même contenu sont clos.
        assertThat(admin.body(admin.get(ADMIN + "/" + second, moderator))
                        .get("status")
                        .asString())
                .isEqualTo("ACTIONED");
        assertThat(code(act(second, "dismissal", Map.of()))).isEqualTo("REPORT_ALREADY_RESOLVED");
        assertThat(audits("LISTING_REMOVED", first)).isEqualTo(1);
        Map<String, Object> audit = AdminApiTestSupport.lastAudit(jdbc, "LISTING_REMOVED", first);
        assertThat(audit.get("actor")).isEqualTo(moderatorUser.getId());
        assertThat(audit.get("ip")).isEqualTo(admin.clientIp());
        assertThat((String) audit.get("before")).contains("OPEN");
        assertThat((String) audit.get("after")).contains(listingId).contains("Arnaque à l'acompte");

        // Annonce retirée : invisible du public, définitive, motif pour le vendeur.
        assertThat(api.get("/api/v1/listings/" + listingId, buyerToken)).hasStatus(404);
        JsonNode mine = api.body(api.get("/api/v1/listings/" + listingId, sellerToken));
        assertThat(mine.get("status").asString()).isEqualTo("REMOVED");
        assertThat(mine.get("removalReason").asString()).isEqualTo("Arnaque à l'acompte");
        assertThat(code(api.call(HttpMethod.POST, "/api/v1/listings/" + listingId + "/resume", null, sellerToken)))
                .isEqualTo("LISTING_STATUS_CONFLICT");
        await().atMost(Duration.ofSeconds(10))
                .until(() -> jdbc.queryForObject(
                                "SELECT count(*) FROM notifications WHERE recipient_id = ? AND type = 'LISTING_REMOVED'",
                                Long.class,
                                seller.getId())
                        == 1);
    }

    @Test
    void reportedMessageIsReviewedInContextAndHidden() {
        String listingId = trade.listing(sellerToken, "50");
        String requestId = api.body(api.call(
                        HttpMethod.POST,
                        "/api/v1/purchase-requests",
                        Map.of("request", Map.of("listingId", listingId, "quantity", "5", "unitCode", "BAG_100KG")),
                        buyerToken))
                .get("id")
                .asString();
        String conversation = api.body(api.call(
                        HttpMethod.POST, "/api/v1/conversations", Map.of("purchaseRequestId", requestId), buyerToken))
                .get("id")
                .asString();
        String last = null;
        for (int i = 1; i <= 7; i++) {
            last = api.body(api.call(
                            HttpMethod.POST,
                            "/api/v1/conversations/" + conversation + "/messages",
                            Map.of("body", "Message " + i),
                            i % 2 == 0 ? sellerToken : buyerToken))
                    .get("id")
                    .asString();
        }
        // Message 7 écrit par l'acheteuse : signalé par le vendeur, pas par un tiers ni par l'auteur.
        assertThat(code(report("MESSAGE", last, "ABUSE", api.tokenFor(RoleCode.BUYER))))
                .isEqualTo("MESSAGE_NOT_FOUND");
        assertThat(code(report("MESSAGE", last, "ABUSE", buyerToken))).isEqualTo("REPORT_TARGET_INVALID");
        String id = reported("MESSAGE", last, sellerToken);

        JsonNode detail = admin.body(admin.get(ADMIN + "/" + id, moderator));
        JsonNode messages = detail.get("messages");
        assertThat(messages).hasSize(6);
        assertThat(messages.get(0).get("body").asString()).isEqualTo("Message 2");
        assertThat(messages.get(5).get("reported").asBoolean()).isTrue();
        assertThat(messages.get(5).get("author").get("displayName").asString()).isEqualTo("Afi Acheteuse");
        assertThat(audits("REPORTED_MESSAGES_VIEWED", id)).isEqualTo(1);

        assertThat(act(id, "message-hiding", Map.of("reason", "Propos injurieux")))
                .hasStatusOk();
        JsonNode thread = api.body(api.get("/api/v1/conversations/" + conversation + "/messages", sellerToken))
                .get("items");
        JsonNode hidden = thread.get(0);
        assertThat(hidden.get("id").asString()).isEqualTo(last);
        assertThat(hidden.get("hidden").asBoolean()).isTrue();
        assertThat(hidden.get("body").isNull()).isTrue();
        // L'équipe garde le texte d'origine ; seule la consultation est rejournalisée.
        assertThat(admin.body(admin.get(ADMIN + "/" + id, moderator))
                        .get("messages")
                        .get(5)
                        .get("body")
                        .asString())
                .isEqualTo("Message 7");
        assertThat(audits("REPORTED_MESSAGES_VIEWED", id)).isEqualTo(2);
        assertThat(audits("MESSAGE_HIDDEN", id)).isEqualTo(1);
    }

    @Test
    void openNeedAndAccountReportsLeadToDismissalOrSuspension() {
        Map<String, Object> need = new HashMap<>();
        need.put("productCode", "SESAME");
        need.put("quantity", "2");
        need.put("unitCode", "TONNE");
        need.put("regionCode", "SAVANES");
        String needId = api.body(
                        api.call(HttpMethod.POST, "/api/v1/purchase-requests", Map.of("request", need), buyerToken))
                .get("id")
                .asString();
        // Un besoin ouvert n'est visible que des producteurs.
        assertThat(code(report("PURCHASE_REQUEST", needId, "SPAM", api.tokenFor(RoleCode.BUYER))))
                .isEqualTo("PURCHASE_REQUEST_NOT_FOUND");
        String needReport = reported("PURCHASE_REQUEST", needId, sellerToken);
        assertThat(code(act(needReport, "listing-removal", Map.of("reason", "Sans rapport"))))
                .isEqualTo("REPORT_ACTION_INVALID");
        MvcTestResult dismissed = act(needReport, "dismissal", Map.of("note", "Besoin légitime"));
        assertThat(dismissed).hasStatusOk();
        assertThat(admin.body(dismissed).get("status").asString()).isEqualTo("DISMISSED");
        assertThat(audits("REPORT_DISMISSED", needReport)).isEqualTo(1);

        assertThat(code(report("USER", seller.getId().toString(), "FRAUD", sellerToken)))
                .isEqualTo("REPORT_TARGET_INVALID");
        assertThat(code(report(
                        "USER", admin.newInternal(RoleCode.SUPPORT).getId().toString(), "FRAUD", buyerToken)))
                .isEqualTo("USER_NOT_FOUND");
        String userReport = reported("USER", seller.getId().toString(), buyerToken);
        // Le support ne traite pas les signalements ; la suspension exige aussi user:suspend.
        assertThat(admin.get(ADMIN, admin.adminToken(RoleCode.SUPPORT))).hasStatus(403);
        assertThat(admin.get(ADMIN, buyerToken)).hasStatus(403);
        MvcTestResult suspended = act(userReport, "user-suspension", Map.of("reason", "Fraudes répétées"));
        assertThat(suspended).hasStatusOk();
        assertThat(admin.body(suspended).get("resolution").asString()).isEqualTo("USER_SUSPENDED");
        assertThat(users.findById(seller.getId())
                        .orElseThrow()
                        .getAccountStatus()
                        .name())
                .isEqualTo("SUSPENDED");
        assertThat(audits("REPORTED_USER_SUSPENDED", userReport)).isEqualTo(1);
    }

    @Test
    void reportsAreRateLimitedAndValidated() {
        Map<String, Object> invalid = new HashMap<>();
        invalid.put("targetType", "LISTING");
        invalid.put("targetId", UUID.randomUUID().toString());
        invalid.put("reason", "FRAUD");
        invalid.put("comment", "x".repeat(501));
        assertThat(api.call(HttpMethod.POST, REPORTS, invalid, buyerToken)).hasStatus(400);
        assertThat(api.call(HttpMethod.POST, REPORTS, invalid, null)).hasStatus(401);
        String reporter = api.tokenFor(RoleCode.BUYER);
        for (int i = 0; i < 10; i++) {
            User target = api.newUser("Cible " + i, RoleCode.PRODUCER);
            assertThat(report("USER", target.getId().toString(), "SPAM", reporter))
                    .hasStatus(201);
        }
        MvcTestResult limited = report("USER", seller.getId().toString(), "SPAM", reporter);
        assertThat(limited).hasStatus(429);
    }
}
