package tg.agriconnect.common.ratelimit;

import java.time.Duration;
import java.util.Objects;

/**
 * Limite de débit : au plus {@code capacity} requêtes par {@code period}, le quota étant rendu en
 * entier à la fin de chaque période (remplissage par intervalle, plus prévisible pour les
 * utilisateurs qu'un remplissage progressif).
 *
 * @param name nom stable de la politique (fait partie de la clé Redis, ex. {@code otp-phone})
 */
public record RateLimitPolicy(String name, long capacity, Duration period) {

    public RateLimitPolicy {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(period, "period");
        if (capacity <= 0 || period.isNegative() || period.isZero()) {
            throw new IllegalArgumentException("capacity et period doivent être positifs");
        }
    }
}
