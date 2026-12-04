package tg.agriconnect.admin.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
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
import tg.agriconnect.identity.domain.RoleCode;
import tg.agriconnect.identity.domain.User;
import tg.agriconnect.identity.infrastructure.UserRepository;
import tg.agriconnect.moderation.application.VerificationService;
import tg.agriconnect.storage.TestImages;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Vérification d'identité (ADR 0012) : dépôt, revue par l'équipe, décision, purge des pièces. */
@IntegrationTest
class IdentityVerificationApiIntegrationTest {

    static final String MINE = "/api/v1/me/verification";
    static final String ADMIN = "/api/v1/admin/verifications";
    static final HttpClient HTTP = HttpClient.newHttpClient();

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
    VerificationService verifications;

    AdminApiTestSupport api;
    User user;
    String userToken;
    User moderatorUser;
    String moderator;

    @BeforeEach
    void setUp() {
        api = new AdminApiTestSupport(mvc, json, jwtEncoder, users);
        user = api.newUser("Kossi Vérifié", RoleCode.PRODUCER);
        userToken = api.userToken(user);
        moderatorUser = api.newInternal(RoleCode.MODERATOR);
        moderator = api.adminToken(moderatorUser);
    }

    private String uploadDocument(String token) {
        byte[] photo = TestImages.jpegWithExif(400, 260, 1);
        MvcTestResult started = api.call(
                HttpMethod.POST,
                MINE + "/documents",
                Map.of("contentType", "image/jpeg", "sizeBytes", photo.length),
                token);
        assertThat(started).hasStatus(201);
        JsonNode upload = api.body(started);
        assertThat(upload.get("uploadUrl").asString()).contains("agriconnect-test-identity");
        try {
            HttpResponse<Void> put = HTTP.send(
                    HttpRequest.newBuilder(URI.create(upload.get("uploadUrl").asString()))
                            .header("Content-Type", "image/jpeg")
                            .PUT(HttpRequest.BodyPublishers.ofByteArray(photo))
                            .build(),
                    HttpResponse.BodyHandlers.discarding());
            assertThat(put.statusCode()).isEqualTo(200);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        return upload.get("documentId").asString();
    }

    private MvcTestResult submit(String front, boolean consent, String token) {
        Map<String, Object> body = new HashMap<>();
        body.put("frontDocumentId", front);
        body.put("consent", consent);
        return api.call(HttpMethod.POST, MINE, body, token);
    }

    private static HttpResponse<byte[]> download(String url) throws Exception {
        return HTTP.send(
                HttpRequest.newBuilder(URI.create(url)).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    private long unreadOf(String type) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM notifications WHERE recipient_id = ? AND type = ?",
                Long.class,
                user.getId(),
                type);
    }

    @Test
    void userSubmitsAndTeamRejectsThenApproves() throws Exception {
        JsonNode initial = api.body(api.get(MINE, userToken));
        assertThat(initial.get("accountStatus").asString()).isEqualTo("UNVERIFIED");
        assertThat(initial.get("requestId").isNull()).isTrue();
        assertThat(initial.get("consentVersion").asString()).isEqualTo(VerificationService.CONSENT_VERSION);

        String front = uploadDocument(userToken);
        MvcTestResult noConsent = submit(front, false, userToken);
        assertThat(noConsent).hasStatus(400);
        assertThat(api.body(noConsent).get("code").asString()).isEqualTo("VERIFICATION_CONSENT_REQUIRED");
        MvcTestResult submitted = submit(front, true, userToken);
        assertThat(submitted).hasStatus(201);
        assertThat(api.body(submitted).get("accountStatus").asString()).isEqualTo("PENDING");
        assertThat(api.body(submit(uploadDocument(userToken), true, userToken))
                        .get("code")
                        .asString())
                .isEqualTo("VERIFICATION_ALREADY_PENDING");
        String requestId = api.body(submitted).get("requestId").asString();

        // Équipe : file, fiche avec la pièce (sans métadonnées), consultation journalisée.
        JsonNode queue =
                api.body(api.get(ADMIN + "?status=PENDING&size=100", moderator)).get("items");
        assertThat(queue.toString()).contains(requestId).contains("Kossi Vérifié");
        JsonNode detail = api.body(api.get(ADMIN + "/" + requestId, moderator));
        HttpResponse<byte[]> image = download(detail.get("frontUrl").asString());
        assertThat(image.statusCode()).isEqualTo(200);
        // URL signée de courte durée, réponse jamais gardée en cache par le navigateur.
        assertThat(detail.get("frontUrl").asString()).contains("X-Amz-Expires=300");
        assertThat(image.headers().firstValue("Cache-Control")).hasValue("no-store");
        assertThat(TestImages.contains(image.body(), TestImages.GPS_MARKER)).isFalse();
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM audit_logs WHERE action = 'VERIFICATION_DOCUMENTS_VIEWED' AND target_id = ?::uuid",
                        Long.class,
                        requestId))
                .isEqualTo(1);

        MvcTestResult rejected = api.call(
                HttpMethod.POST,
                ADMIN + "/" + requestId + "/rejection",
                Map.of("reason", "Photo floue, nom illisible"),
                moderator);
        assertThat(rejected).hasStatusOk();
        JsonNode afterReject = api.body(api.get(MINE, userToken));
        assertThat(afterReject.get("accountStatus").asString()).isEqualTo("REJECTED");
        assertThat(afterReject.get("rejectionReason").asString()).isEqualTo("Photo floue, nom illisible");
        Map<String, Object> audit = AdminApiTestSupport.lastAudit(jdbc, "VERIFICATION_REJECTED", requestId);
        assertThat(audit.get("actor")).isEqualTo(moderatorUser.getId());
        assertThat(audit.get("ip")).isEqualTo(api.clientIp());
        assertThat((String) audit.get("before")).contains("PENDING");
        assertThat((String) audit.get("after")).contains("REJECTED").contains("Photo floue, nom illisible");
        assertThat(api.body(api.call(HttpMethod.POST, ADMIN + "/" + requestId + "/approval", null, moderator))
                        .get("code")
                        .asString())
                .isEqualTo("VERIFICATION_ALREADY_DECIDED");
        await().atMost(Duration.ofSeconds(10)).until(() -> unreadOf("VERIFICATION_REJECTED") == 1);

        // Nouvelle demande, validée.
        String second = api.body(submit(uploadDocument(userToken), true, userToken))
                .get("requestId")
                .asString();
        assertThat(api.call(HttpMethod.POST, ADMIN + "/" + second + "/approval", null, moderator))
                .hasStatusOk();
        assertThat(api.body(api.get(MINE, userToken)).get("accountStatus").asString())
                .isEqualTo("VERIFIED");
        assertThat(api.body(submit(uploadDocument(userToken), true, userToken))
                        .get("code")
                        .asString())
                .isEqualTo("VERIFICATION_ALREADY_VERIFIED");
        await().atMost(Duration.ofSeconds(10)).until(() -> unreadOf("VERIFICATION_APPROVED") == 1);

        // Purge 30 jours après la décision : pièces supprimées, décision gardée.
        jdbc.update(
                "UPDATE identity_verifications SET decided_at = now() - interval '31 days' WHERE user_id = ?",
                user.getId());
        verifications.purgeDecidedDocuments();
        JsonNode purged = api.body(api.get(ADMIN + "/" + second, moderator));
        assertThat(purged.get("frontUrl").isNull()).isTrue();
        assertThat(purged.get("documentsPurgedAt").isNull()).isFalse();
        assertThat(purged.get("status").asString()).isEqualTo("APPROVED");
        assertThat(download(detail.get("frontUrl").asString()).statusCode()).isEqualTo(404);
    }

    @Test
    void documentsAndReviewAreRestricted() {
        User other = api.newUser("Afi Autre", RoleCode.PRODUCER);
        String foreignDocument = uploadDocument(api.userToken(other));
        MvcTestResult foreign = submit(foreignDocument, true, userToken);
        assertThat(foreign).hasStatus(404);
        assertThat(api.body(foreign).get("code").asString()).isEqualTo("MEDIA_NOT_FOUND");
        // Un document d'identité n'est pas une photo d'annonce.
        assertThat(api.get("/api/v1/media/" + foreignDocument, api.userToken(other)))
                .hasStatus(404);

        assertThat(api.get(ADMIN, api.adminToken(RoleCode.SUPPORT))).hasStatus(403);
        assertThat(api.get(ADMIN, userToken)).hasStatus(403);
        assertThat(api.get(MINE, null)).hasStatus(401);
        assertThat(api.call(
                        HttpMethod.POST,
                        ADMIN + "/" + java.util.UUID.randomUUID() + "/rejection",
                        Map.of("reason", "x"),
                        moderator))
                .hasStatus(400);
        assertThat(api.call(HttpMethod.POST, ADMIN + "/" + java.util.UUID.randomUUID() + "/approval", null, moderator))
                .hasStatus(404);
    }
}
