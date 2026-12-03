package tg.agriconnect.common.idempotency;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import tg.agriconnect.IntegrationTest;
import tools.jackson.databind.json.JsonMapper;

/** Idempotency-Key sur Redis réel : rejeu, corps différent, échec non mémorisé, clé par utilisateur. */
@IntegrationTest
class IdempotencyFilterIntegrationTest {

    private static final String PATH = "/api/v1/test-idempotent";

    @Autowired
    StringRedisTemplate redis;

    @Autowired
    JsonMapper json;

    IdempotencyFilter filter;
    AtomicInteger calls;
    int nextStatus;

    @BeforeEach
    void setUp() {
        filter = new IdempotencyFilter(redis, json, List.of(IdempotentEndpoint.post(PATH)));
        calls = new AtomicInteger();
        nextStatus = 201;
        authenticate(UUID.randomUUID());
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private static void authenticate(UUID user) {
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(
                        user.toString(), null, AuthorityUtils.createAuthorityList("x")));
    }

    /** Contrôleur factice : compte les appels et renvoie le numéro de l'appel. */
    private final FilterChain chain = (request, response) -> {
        String body = new String(request.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        int call = calls.incrementAndGet();
        HttpServletResponse http = (HttpServletResponse) response;
        http.setStatus(nextStatus);
        http.setContentType("application/json");
        http.getWriter().write("{\"call\":" + call + ",\"echo\":" + body + "}");
    };

    private MockHttpServletResponse post(String key, String body) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", PATH);
        request.setContentType("application/json");
        request.setContent(body.getBytes(StandardCharsets.UTF_8));
        if (key != null) {
            request.addHeader(IdempotencyFilter.HEADER, key);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, chain);
        return response;
    }

    @Test
    void replaysTheOriginalResponseWithoutCallingTheControllerAgain() throws Exception {
        String key = UUID.randomUUID().toString();
        MockHttpServletResponse first = post(key, "{\"q\":1}");
        MockHttpServletResponse second = post(key, "{\"q\":1}");

        assertThat(first.getStatus()).isEqualTo(201);
        assertThat(second.getStatus()).isEqualTo(201);
        assertThat(second.getContentAsString())
                .isEqualTo(first.getContentAsString())
                .contains("\"call\":1");
        assertThat(second.getHeader(IdempotencyFilter.REPLAYED_HEADER)).isEqualTo("true");
        assertThat(first.getHeader(IdempotencyFilter.REPLAYED_HEADER)).isNull();
        assertThat(calls.get()).isEqualTo(1);
    }

    @Test
    void rejectsTheSameKeyWithAnotherBody() throws Exception {
        String key = UUID.randomUUID().toString();
        post(key, "{\"q\":1}");
        MockHttpServletResponse reused = post(key, "{\"q\":2}");
        assertThat(reused.getStatus()).isEqualTo(422);
        assertThat(reused.getContentAsString()).contains("IDEMPOTENCY_KEY_REUSED");
        assertThat(calls.get()).isEqualTo(1);
    }

    @Test
    void doesNotRememberFailuresSoTheClientCanRetry() throws Exception {
        String key = UUID.randomUUID().toString();
        nextStatus = 503;
        assertThat(post(key, "{}").getStatus()).isEqualTo(503);
        nextStatus = 201;
        assertThat(post(key, "{}").getContentAsString()).contains("\"call\":2");
    }

    @Test
    void keysAreScopedToTheUser() throws Exception {
        String key = UUID.randomUUID().toString();
        post(key, "{}");
        authenticate(UUID.randomUUID());
        assertThat(post(key, "{}").getContentAsString()).contains("\"call\":2");
    }

    @Test
    void rejectsMalformedKeysAndIgnoresRequestsWithoutKey() throws Exception {
        MockHttpServletResponse invalid = post("not valid!", "{}");
        assertThat(invalid.getStatus()).isEqualTo(400);
        assertThat(invalid.getContentAsString()).contains("IDEMPOTENCY_KEY_INVALID");
        assertThat(calls.get()).isZero();

        post(null, "{}");
        post(null, "{}");
        assertThat(calls.get()).isEqualTo(2);
    }

    @Test
    void storesNoPlainKeyOrUserInRedisKeys() throws Exception {
        String key = "plain-key-" + UUID.randomUUID();
        post(key, "{}");
        assertThat(redis.keys("idempotency:*" + key + "*")).isEmpty();
    }
}
