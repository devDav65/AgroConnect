package tg.agriconnect.identity.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tg.agriconnect.IntegrationTest;
import tg.agriconnect.RecordingSmsSender;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Limites de débit de {@code /api/v1/auth/**} et du changement de mot de passe (429 + Retry-After). */
@IntegrationTest
class AuthRateLimitIntegrationTest {

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JsonMapper json;

    @Autowired
    RecordingSmsSender sms;

    AuthApiTestSupport api;

    @BeforeEach
    void setUp() {
        api = new AuthApiTestSupport(mvc, json, sms);
    }

    private static void assertTooManyRequests(MvcTestResult result) {
        assertThat(result).hasStatus(429).containsHeader("Retry-After");
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("TOO_MANY_REQUESTS");
        assertThat(Long.parseLong(result.getResponse().getHeader("Retry-After")))
                .isPositive();
    }

    @Test
    void loginIsLimitedPerPhoneEvenWithTheRightPasswordAfterwards() {
        String phone = AuthApiTestSupport.randomPhone();
        api.register(phone);
        Map<String, String> wrong = Map.of("phone", phone, "password", "essai-en-serie");

        for (int i = 0; i < 10; i++) {
            assertThat(api.post("/api/v1/auth/login", wrong)).hasStatus(401);
        }

        assertTooManyRequests(api.post("/api/v1/auth/login", wrong));
        assertTooManyRequests(
                api.post("/api/v1/auth/login", Map.of("phone", phone, "password", AuthApiTestSupport.STRONG_PASSWORD)));
    }

    @Test
    void registrationIsLimitedPerIp() {
        String phone = AuthApiTestSupport.randomPhone();
        Map<String, Object> invalid =
                api.registerBody(phone, "123456", AuthApiTestSupport.STRONG_PASSWORD, List.of("EXPERT"));

        for (int i = 0; i < 30; i++) {
            assertThat(api.post("/api/v1/auth/register", invalid)).hasStatus(400);
        }

        assertTooManyRequests(api.post("/api/v1/auth/register", invalid));
        // Une autre IP n'est pas concernée.
        assertThat(new AuthApiTestSupport(mvc, json, sms).post("/api/v1/auth/register", invalid))
                .hasStatus(400);
    }

    @Test
    void passwordResetIsLimitedPerPhone() {
        String phone = AuthApiTestSupport.randomPhone();
        Map<String, String> attempt =
                Map.of("phone", phone, "otp", "123456", "newPassword", AuthApiTestSupport.RESET_PASSWORD);

        for (int i = 0; i < 10; i++) {
            assertThat(api.post("/api/v1/auth/password-reset", attempt)).hasStatus(400);
        }

        assertTooManyRequests(api.post("/api/v1/auth/password-reset", attempt));
    }

    @Test
    void changingPasswordIsLimitedPerUser() {
        JsonNode tokens = api.register(AuthApiTestSupport.randomPhone());
        String access = tokens.get("accessToken").asString();
        Map<String, String> guess =
                Map.of("currentPassword", "devinette", "newPassword", AuthApiTestSupport.CHANGED_PASSWORD);

        for (int i = 0; i < 10; i++) {
            assertThat(api.call(HttpMethod.PUT, "/api/v1/me/password", guess, access))
                    .hasStatus(400);
        }

        assertTooManyRequests(api.call(HttpMethod.PUT, "/api/v1/me/password", guess, access));
    }
}
