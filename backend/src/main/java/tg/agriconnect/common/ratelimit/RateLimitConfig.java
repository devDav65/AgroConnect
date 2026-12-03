package tg.agriconnect.common.ratelimit;

import io.github.bucket4j.distributed.ExpirationAfterWriteStrategy;
import io.github.bucket4j.distributed.proxy.ProxyManager;
import io.github.bucket4j.redis.lettuce.Bucket4jLettuce;
import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;

/**
 * Bucket4j sur Redis (même hôte, même mot de passe que Spring Data Redis). Les clés expirent dès
 * que le seau est de nouveau plein (+ 10 s de marge) : Redis ne garde que les compteurs utiles.
 *
 * <p>Client Lettuce dédié : Bucket4j garde sa connexion, alors que la fabrique de Spring Data
 * Redis recrée son client quand elle est arrêtée puis redémarrée (cycle de vie Spring).
 */
@Configuration(proxyBeanMethods = false)
class RateLimitConfig {

    @Bean(destroyMethod = "shutdown")
    RedisClient rateLimitRedisClient(LettuceConnectionFactory connectionFactory) {
        RedisStandaloneConfiguration config = connectionFactory.getStandaloneConfiguration();
        RedisURI.Builder uri = RedisURI.builder()
                .withHost(config.getHostName())
                .withPort(config.getPort())
                .withDatabase(config.getDatabase());
        config.getPassword().toOptional().ifPresent(password -> {
            if (config.getUsername() != null) {
                uri.withAuthentication(config.getUsername(), password);
            } else {
                uri.withPassword(password);
            }
        });
        return RedisClient.create(uri.build());
    }

    @Bean
    ProxyManager<byte[]> rateLimitProxyManager(RedisClient rateLimitRedisClient) {
        return Bucket4jLettuce.casBasedBuilder(rateLimitRedisClient)
                .expirationAfterWrite(
                        ExpirationAfterWriteStrategy.basedOnTimeForRefillingBucketUpToMax(Duration.ofSeconds(10)))
                .build();
    }
}
