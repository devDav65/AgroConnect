package tg.agriconnect.common.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import tg.agriconnect.IntegrationTest;
import tg.agriconnect.common.error.BusinessException;
import tg.agriconnect.common.error.CommonErrorCode;
import tg.agriconnect.common.error.ProblemDetails;

@IntegrationTest
class RateLimiterIntegrationTest {

    @Autowired
    RateLimiter rateLimiter;

    @Autowired
    StringRedisTemplate redis;

    private static RateLimitPolicy uniquePolicy(long capacity, Duration period) {
        return new RateLimitPolicy("test-" + UUID.randomUUID(), capacity, period);
    }

    @Test
    void rejectsBeyondCapacityWithRetryAfter() {
        RateLimitPolicy policy = uniquePolicy(3, Duration.ofMinutes(10));
        for (int i = 0; i < 3; i++) {
            rateLimiter.consume(policy, "+22890000001");
        }

        assertThatThrownBy(() -> rateLimiter.consume(policy, "+22890000001"))
                .isInstanceOfSatisfying(BusinessException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo(CommonErrorCode.TOO_MANY_REQUESTS);
                    assertThat((Long) ex.getProperties().get(ProblemDetails.RETRY_AFTER_SECONDS))
                            .isBetween(1L, Duration.ofMinutes(10).toSeconds());
                });
    }

    @Test
    void subjectsHaveIndependentQuotas() {
        RateLimitPolicy policy = uniquePolicy(1, Duration.ofMinutes(10));
        rateLimiter.consume(policy, "203.0.113.1");

        assertThatCode(() -> rateLimiter.consume(policy, "203.0.113.2")).doesNotThrowAnyException();
        assertThatThrownBy(() -> rateLimiter.consume(policy, "203.0.113.1")).isInstanceOf(BusinessException.class);
    }

    @Test
    void redisKeyDoesNotContainTheSubjectAndExpires() {
        RateLimitPolicy policy = uniquePolicy(5, Duration.ofMinutes(1));
        rateLimiter.consume(policy, "+22890000002");

        var keys = redis.keys("rate-limit:" + policy.name() + ":*");
        assertThat(keys).hasSize(1);
        String key = keys.iterator().next();
        assertThat(key).doesNotContain("22890000002");
        assertThat(redis.getExpire(key)).isPositive();
    }
}
