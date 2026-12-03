package tg.agriconnect.identity.application;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tg.agriconnect.common.crypto.Hashes;
import tg.agriconnect.common.error.BusinessException;

/**
 * Défis de connexion au back-office dans Redis (ADR 0005) : valeur opaque de 256 bits remise au
 * client, seule son empreinte SHA-256 sert de clé. Un défi est lié à un compte et à une étape,
 * expire après {@code app.mfa.challenge-ttl}, ne sert qu'une fois et tombe après trop de codes faux.
 * Le secret TOTP en cours d'enrôlement y est gardé chiffré.
 */
@Component
class AdminChallengeStore {

    private static final String PREFIX = "admin-challenge:";
    private static final int TOKEN_BYTES = 32;

    record Challenge(String key, UUID userId, AdminLoginStep step, byte[] pendingSecret) {}

    record Issued(String token, Instant expiresAt) {}

    private final StringRedisTemplate redis;
    private final MfaProperties properties;
    private final SecureRandom random = new SecureRandom();

    AdminChallengeStore(StringRedisTemplate redis, MfaProperties properties) {
        this.redis = redis;
        this.properties = properties;
    }

    Issued create(UUID userId, AdminLoginStep step, Instant now) {
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String key = key(token);
        redis.opsForHash().putAll(key, Map.of("user", userId.toString(), "step", step.name(), "attempts", "0"));
        redis.expire(key, properties.challengeTtl());
        return new Issued(token, now.plus(properties.challengeTtl()));
    }

    /** Défi valide pour l'étape attendue, sinon {@code ADMIN_CHALLENGE_INVALID}. */
    Challenge require(String token, AdminLoginStep expected) {
        if (token == null || token.isBlank() || token.length() > 128) {
            throw invalid();
        }
        String key = key(token);
        List<Object> values = redis.opsForHash().multiGet(key, List.of("user", "step", "secret"));
        if (values.get(0) == null || !expected.name().equals(values.get(1))) {
            throw invalid();
        }
        byte[] secret = values.get(2) == null ? null : Base64.getDecoder().decode((String) values.get(2));
        return new Challenge(key, UUID.fromString((String) values.get(0)), expected, secret);
    }

    void attachPendingSecret(Challenge challenge, byte[] encryptedSecret) {
        redis.opsForHash().put(challenge.key(), "secret", Base64.getEncoder().encodeToString(encryptedSecret));
    }

    /** Code faux : renvoie les essais restants ; le défi est supprimé au dernier. */
    int recordFailure(Challenge challenge) {
        long attempts = redis.opsForHash().increment(challenge.key(), "attempts", 1);
        int remaining = (int) Math.max(0, properties.maxAttempts() - attempts);
        if (remaining == 0) {
            redis.delete(challenge.key());
        }
        return remaining;
    }

    /** Consomme le défi ; un second appel concurrent échoue (usage unique). */
    void consume(Challenge challenge) {
        if (!Boolean.TRUE.equals(redis.delete(challenge.key()))) {
            throw invalid();
        }
    }

    private static String key(String token) {
        return PREFIX + Hashes.sha256Hex(token);
    }

    private static BusinessException invalid() {
        return new BusinessException(
                IdentityErrorCode.ADMIN_CHALLENGE_INVALID, "Connexion expirée ou invalide : recommencer");
    }
}
