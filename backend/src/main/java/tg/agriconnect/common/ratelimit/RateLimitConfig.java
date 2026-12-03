package tg.agriconnect.common.ratelimit;

import io.github.bucket4j.distributed.ExpirationAfterWriteStrategy;
import io.github.bucket4j.distributed.proxy.ProxyManager;
import io.github.bucket4j.redis.lettuce.Bucket4jLettuce;
import io.lettuce.core.RedisClient;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;

/**
 * Bucket4j sur le client Lettuce créé par Spring Data Redis (même hôte, même mot de passe). Les
 * clés expirent dès que le seau est de nouveau plein (+ 10 s de marge) : Redis ne garde que les
 * compteurs utiles.
 */
@Configuration(proxyBeanMethods = false)
class RateLimitConfig {

    @Bean
    ProxyManager<byte[]> rateLimitProxyManager(LettuceConnectionFactory connectionFactory) {
        if (!(connectionFactory.getRequiredNativeClient() instanceof RedisClient redisClient)) {
            throw new IllegalStateException("Le rate limiting attend un Redis autonome (pas de cluster)");
        }
        return Bucket4jLettuce.casBasedBuilder(redisClient)
                .expirationAfterWrite(
                        ExpirationAfterWriteStrategy.basedOnTimeForRefillingBucketUpToMax(Duration.ofSeconds(10)))
                .build();
    }
}
