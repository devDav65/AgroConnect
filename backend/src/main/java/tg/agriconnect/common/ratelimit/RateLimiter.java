package tg.agriconnect.common.ratelimit;

import io.github.bucket4j.BucketConfiguration;
import io.github.bucket4j.ConsumptionProbe;
import io.github.bucket4j.distributed.proxy.ProxyManager;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Service;
import tg.agriconnect.common.error.BusinessException;
import tg.agriconnect.common.error.CommonErrorCode;
import tg.agriconnect.common.error.ProblemDetails;

/**
 * Limitation de débit partagée entre instances (Bucket4j, état dans Redis).
 *
 * <p>Le sujet (numéro de téléphone, IP…) est haché en SHA-256 dans la clé Redis : aucune donnée
 * personnelle en clair dans Redis.
 */
@Service
public class RateLimiter {

    private static final String KEY_PREFIX = "rate-limit:";

    private final ProxyManager<byte[]> proxyManager;

    RateLimiter(ProxyManager<byte[]> proxyManager) {
        this.proxyManager = proxyManager;
    }

    /**
     * Consomme une requête du quota de {@code subject} pour {@code policy}.
     *
     * @throws BusinessException {@code TOO_MANY_REQUESTS} (429) avec {@code retryAfterSeconds}
     *     si le quota est épuisé
     */
    public void consume(RateLimitPolicy policy, String subject) {
        BucketConfiguration configuration = BucketConfiguration.builder()
                .addLimit(
                        limit -> limit.capacity(policy.capacity()).refillIntervally(policy.capacity(), policy.period()))
                .build();
        ConsumptionProbe probe = proxyManager
                .builder()
                .build(key(policy, subject), () -> configuration)
                .tryConsumeAndReturnRemaining(1);
        if (!probe.isConsumed()) {
            long retryAfter =
                    Math.max(1, TimeUnit.NANOSECONDS.toSeconds(probe.getNanosToWaitForRefill() + 999_999_999L));
            throw new BusinessException(
                    CommonErrorCode.TOO_MANY_REQUESTS,
                    "Trop de requêtes (" + policy.name() + ")",
                    Map.of(ProblemDetails.RETRY_AFTER_SECONDS, retryAfter));
        }
    }

    static byte[] key(RateLimitPolicy policy, String subject) {
        return (KEY_PREFIX + policy.name() + ":" + sha256Hex(subject)).getBytes(StandardCharsets.UTF_8);
    }

    private static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 est toujours disponible", impossible);
        }
    }
}
