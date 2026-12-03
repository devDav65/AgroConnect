package tg.agriconnect.identity.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tg.agriconnect.IntegrationTest;
import tg.agriconnect.RecordingSmsSender;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Rejeu toléré d'un refresh token pendant la période de grâce (ADR 0004). */
@IntegrationTest
class RefreshGracePeriodIntegrationTest {

    private static final String REFRESH = "/api/v1/auth/refresh";

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JsonMapper json;

    @Autowired
    RecordingSmsSender sms;

    @Autowired
    JdbcTemplate jdbc;

    AuthApiTestSupport api;
    UUID device;
    JsonNode login;
    String firstRefresh;
    UUID sessionId;
    UUID userId;

    @BeforeEach
    void setUp() {
        api = new AuthApiTestSupport(mvc, json, sms);
        String phone = AuthApiTestSupport.randomPhone();
        api.register(phone);
        device = UUID.randomUUID();
        login = api.loginOnDevice(phone, AuthApiTestSupport.STRONG_PASSWORD, device);
        firstRefresh = login.get("refreshToken").asString();
        sessionId = UUID.fromString(login.get("sessionId").asString());
        userId = UUID.fromString(login.get("userId").asString());
    }

    private MvcTestResult refresh(String refreshToken, Object deviceId) {
        Map<String, Object> body = new HashMap<>();
        body.put("refreshToken", refreshToken);
        if (deviceId != null) {
            body.put("deviceId", deviceId.toString());
        }
        return api.post(REFRESH, body);
    }

    private String rotate(String refreshToken) {
        MvcTestResult result = refresh(refreshToken, device);
        assertThat(result).hasStatusOk();
        return api.body(result).get("refreshToken").asString();
    }

    private static void assertProblem(MvcTestResult result, int status, String code) {
        assertThat(result).hasStatus(status).bodyJson().extractingPath("$.code").isEqualTo(code);
    }

    private String auditActions() {
        return String.join(
                ",",
                jdbc.queryForList(
                        "SELECT action FROM audit_logs WHERE target_id = ? ORDER BY occurred_at",
                        String.class,
                        sessionId));
    }

    private String revokeReason() {
        return jdbc.queryForObject("SELECT revoke_reason FROM user_sessions WHERE id = ?", String.class, sessionId);
    }

    private void assertReuseDetected(MvcTestResult result) {
        assertProblem(result, 401, "REFRESH_TOKEN_REUSED");
        assertThat(revokeReason()).isEqualTo("TOKEN_REUSE");
        assertThat(auditActions()).endsWith("REFRESH_TOKEN_REUSED");
    }

    @Test
    void deviceIdIsRecordedOnTheSession() {
        assertThat(jdbc.queryForObject("SELECT device_id FROM user_sessions WHERE id = ?", UUID.class, sessionId))
                .isEqualTo(device);
    }

    @Test
    void lostResponseReplayedBySameDeviceGetsANewPairAndRevokesTheLostSuccessor() {
        String lostSuccessor = rotate(firstRefresh);

        MvcTestResult replay = refresh(firstRefresh, device);

        assertThat(replay).hasStatusOk();
        String newRefresh = api.body(replay).get("refreshToken").asString();
        assertThat(newRefresh).isNotIn(firstRefresh, lostSuccessor);
        assertThat(api.body(replay).get("sessionId").asString()).isEqualTo(sessionId.toString());
        // Une seule paire valide dans la famille : le successeur perdu est révoqué.
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM refresh_tokens WHERE session_id = ? AND used_at IS NULL"
                                + " AND revoked_at IS NULL",
                        Integer.class,
                        sessionId))
                .isEqualTo(1);
        assertThat(revokeReason()).isNull();
        assertThat(auditActions()).endsWith("REFRESH_TOKEN_GRACE_REPLAYED");
        String details = jdbc.queryForObject(
                "SELECT after_state::text FROM audit_logs WHERE target_id = ? AND action = ?",
                String.class,
                sessionId,
                "REFRESH_TOKEN_GRACE_REPLAYED");
        assertThat(details).contains("delayMs").doesNotContain(firstRefresh, lostSuccessor, newRefresh);

        // La nouvelle paire fonctionne ; le successeur révoqué, s'il revient, est une réutilisation.
        String next = rotate(newRefresh);
        assertThat(next).isNotBlank();
        assertReuseDetected(refresh(lostSuccessor, device));
    }

    @Test
    void replayCanHappenSeveralTimesWithinTheGracePeriod() {
        rotate(firstRefresh);
        assertThat(refresh(firstRefresh, device)).hasStatusOk();
        MvcTestResult again = refresh(firstRefresh, device);

        assertThat(again).hasStatusOk();
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM refresh_tokens WHERE session_id = ? AND used_at IS NULL"
                                + " AND revoked_at IS NULL",
                        Integer.class,
                        sessionId))
                .isEqualTo(1);
    }

    @Test
    void replayAfterTheSuccessorWasUsedIsReuse() {
        String successor = rotate(firstRefresh);
        rotate(successor);

        assertReuseDetected(refresh(firstRefresh, device));
    }

    @Test
    void replayAfterTheGracePeriodIsReuse() {
        rotate(firstRefresh);
        jdbc.update(
                "UPDATE refresh_tokens SET used_at = used_at - interval '61 seconds'"
                        + " WHERE session_id = ? AND used_at IS NOT NULL",
                sessionId);

        assertReuseDetected(refresh(firstRefresh, device));
    }

    @Test
    void replayFromAnotherDeviceIsReuse() {
        rotate(firstRefresh);

        assertReuseDetected(refresh(firstRefresh, UUID.randomUUID()));
    }

    @Test
    void replayWithoutDeviceIdIsReuse() {
        rotate(firstRefresh);

        assertReuseDetected(refresh(firstRefresh, null));
    }

    @Test
    void sessionOpenedWithoutDeviceIdKeepsTheStrictRule() {
        JsonNode noDevice = api.register(AuthApiTestSupport.randomPhone());
        String token = noDevice.get("refreshToken").asString();
        assertThat(refresh(token, null)).hasStatusOk();

        assertProblem(refresh(token, null), 401, "REFRESH_TOKEN_REUSED");
    }

    /** Un identifiant qui n'est pas un UUID est refusé dès la lecture du JSON (erreur de type). */
    @Test
    void deviceIdMustBeAUuid() {
        assertProblem(refresh(firstRefresh, "tecno-spark-10"), 400, "MALFORMED_REQUEST");
        assertProblem(
                api.post(
                        "/api/v1/auth/login",
                        Map.of("phone", "+22890000000", "password", "x", "deviceId", "pas-un-uuid")),
                400,
                "MALFORMED_REQUEST");
    }
}
