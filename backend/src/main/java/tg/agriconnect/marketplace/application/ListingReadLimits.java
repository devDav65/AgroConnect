package tg.agriconnect.marketplace.application;

import java.time.Duration;
import org.springframework.stereotype.Component;
import tg.agriconnect.common.ratelimit.RateLimitPolicy;
import tg.agriconnect.common.ratelimit.RateLimiter;

/** Limite de lecture publique (sans compte) par IP : recherche et fiche d'annonce. */
@Component
public class ListingReadLimits {

    static final RateLimitPolicy PUBLIC_READS_PER_IP =
            new RateLimitPolicy("listing-read-ip", 300, Duration.ofMinutes(5));

    private final RateLimiter rateLimiter;

    ListingReadLimits(RateLimiter rateLimiter) {
        this.rateLimiter = rateLimiter;
    }

    public void consume(String ip) {
        rateLimiter.consume(PUBLIC_READS_PER_IP, ip);
    }
}
