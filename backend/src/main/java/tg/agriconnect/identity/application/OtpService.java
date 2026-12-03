package tg.agriconnect.identity.application;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;
import tg.agriconnect.common.crypto.Hashes;
import tg.agriconnect.common.error.BusinessException;
import tg.agriconnect.common.error.ProblemDetails;
import tg.agriconnect.common.logging.PhoneMasker;
import tg.agriconnect.common.ratelimit.RateLimitPolicy;
import tg.agriconnect.common.ratelimit.RateLimiter;
import tg.agriconnect.identity.domain.OtpPurpose;
import tg.agriconnect.identity.domain.User;
import tg.agriconnect.identity.infrastructure.UserRepository;
import tg.agriconnect.notification.SmsDeliveryException;
import tg.agriconnect.notification.SmsSender;

/**
 * Codes OTP à 6 chiffres envoyés par SMS (CLAUDE.md §5, ADR 0003).
 *
 * <ul>
 *   <li>Code tiré par {@link SecureRandom}, stocké dans Redis sous forme de HMAC-SHA256 (clé
 *       {@code OTP_PEPPER}) lié au numéro et à l'usage ; TTL 5 min ; usage unique.
 *   <li>5 essais au plus, comptés atomiquement (script Lua) ; comparaison en temps constant.
 *   <li>Nouveau code après 60 s au plus tôt, plus des limites par numéro et par IP.
 *   <li>Anti-énumération : la demande se termine de la même façon que le numéro ait un compte ou
 *       non. Inscription d'un numéro déjà inscrit → SMS « vous avez déjà un compte » au lieu d'un
 *       code ; réinitialisation pour un numéro inconnu → aucun SMS.
 * </ul>
 *
 * <p>Les clés Redis ne contiennent qu'une empreinte SHA-256 du numéro.
 */
@Service
public class OtpService {

    private static final Logger log = LoggerFactory.getLogger(OtpService.class);

    /** Par numéro, tous usages confondus. */
    static final RateLimitPolicy PER_PHONE = new RateLimitPolicy("otp-phone", 5, Duration.ofHours(1));

    /**
     * Par IP. Large exprès : les opérateurs mobiles partagent souvent une IP entre de nombreux
     * abonnés (CGNAT). À ajuster avec les métriques du pilote (phase 4).
     */
    static final RateLimitPolicy PER_IP = new RateLimitPolicy("otp-ip", 30, Duration.ofMinutes(10));

    static final String REMAINING_ATTEMPTS = "remainingAttempts";

    /** Remplace le code en cours (et remet les essais à zéro), avec son TTL, en une seule opération. */
    private static final RedisScript<Long> STORE = RedisScript.of("""
            redis.call('DEL', KEYS[1])
            redis.call('HSET', KEYS[1], 'hmac', ARGV[1], 'attempts', 0)
            redis.call('PEXPIRE', KEYS[1], ARGV[2])
            return 1
            """, Long.class);

    /** Compte un essai et renvoie {essais, hmac}, ou {-1} s'il n'y a pas de code en cours. */
    @SuppressWarnings("rawtypes")
    private static final RedisScript<List> CHECK = RedisScript.of("""
            local hmac = redis.call('HGET', KEYS[1], 'hmac')
            if not hmac then return {-1} end
            local attempts = redis.call('HINCRBY', KEYS[1], 'attempts', 1)
            return {attempts, hmac}
            """, List.class);

    private final StringRedisTemplate redis;
    private final RateLimiter rateLimiter;
    private final UserRepository users;
    private final SmsSender smsSender;
    private final OtpProperties properties;
    private final byte[] pepper;
    private final SecureRandom random = new SecureRandom();

    OtpService(
            StringRedisTemplate redis,
            RateLimiter rateLimiter,
            UserRepository users,
            SmsSender smsSender,
            OtpProperties properties) {
        this.redis = redis;
        this.rateLimiter = rateLimiter;
        this.users = users;
        this.smsSender = smsSender;
        this.properties = properties;
        this.pepper = properties.pepperBytes();
    }

    /**
     * Demande d'un code pour {@code phoneE164} (déjà normalisé, {@code +228XXXXXXXX}).
     *
     * @param clientIp IP du client pour la limite par IP ({@code null} hors requête HTTP)
     * @throws BusinessException {@code OTP_RESEND_TOO_EARLY}, {@code TOO_MANY_REQUESTS} ou
     *     {@code SMS_DELIVERY_FAILED}
     */
    public void request(String phoneE164, OtpPurpose purpose, String clientIp) {
        requireTogoPhone(phoneE164);
        enforceResendDelay(phoneE164, purpose);
        rateLimiter.consume(PER_PHONE, phoneE164);
        if (clientIp != null) {
            rateLimiter.consume(PER_IP, clientIp);
        }

        Optional<User> existing = users.findByPhoneE164(phoneE164);
        switch (purpose) {
            case SIGNUP -> {
                if (existing.isPresent()) {
                    log.info("OTP d'inscription demandé pour un numéro déjà inscrit ({})", PhoneMasker.mask(phoneE164));
                    send(phoneE164, SmsMessages.alreadyRegistered(), purpose);
                    return;
                }
            }
            case PASSWORD_RESET -> {
                if (existing.filter(user -> user.isActive() && !user.isInternal())
                        .isEmpty()) {
                    log.info(
                            "OTP de réinitialisation ignoré : aucun compte utilisateur actif ({})",
                            PhoneMasker.mask(phoneE164));
                    return;
                }
            }
        }

        String code = "%06d".formatted(random.nextInt(1_000_000));
        redis.execute(
                STORE,
                List.of(codeKey(phoneE164, purpose)),
                hmac(phoneE164, purpose, code),
                Long.toString(properties.ttl().toMillis()));
        send(phoneE164, SmsMessages.otp(code, properties.ttl()), purpose);
        log.info("OTP {} envoyé à {}", purpose, PhoneMasker.mask(phoneE164));
    }

    /**
     * Vérifie et consomme le code (usage unique).
     *
     * @throws BusinessException {@code OTP_INVALID} (avec {@code remainingAttempts}), {@code
     *     OTP_EXPIRED} ou {@code OTP_TOO_MANY_ATTEMPTS}
     */
    public void verify(String phoneE164, OtpPurpose purpose, String code) {
        String key = codeKey(phoneE164, purpose);
        List<?> result = redis.execute(CHECK, List.of(key));
        if (result == null || result.isEmpty() || ((Number) result.getFirst()).longValue() < 0) {
            throw new BusinessException(IdentityErrorCode.OTP_EXPIRED, "Aucun code en cours");
        }
        long attempts = ((Number) result.get(0)).longValue();
        String storedHmac = (String) result.get(1);

        boolean matches = code != null
                && code.matches("\\d{6}")
                && Hashes.constantTimeEquals(hmac(phoneE164, purpose, code), storedHmac);
        if (matches) {
            // Seul l'appel qui supprime la clé gagne : deux vérifications simultanées du même code ne passent pas.
            if (Boolean.TRUE.equals(redis.delete(key))) {
                return;
            }
            throw new BusinessException(IdentityErrorCode.OTP_EXPIRED, "Code déjà utilisé");
        }
        if (attempts >= properties.maxAttempts()) {
            redis.delete(key);
            log.warn("OTP {} annulé après {} essais ({})", purpose, attempts, PhoneMasker.mask(phoneE164));
            throw new BusinessException(IdentityErrorCode.OTP_TOO_MANY_ATTEMPTS, "Trop d'essais");
        }
        throw new BusinessException(
                IdentityErrorCode.OTP_INVALID,
                "Code incorrect",
                Map.of(REMAINING_ATTEMPTS, properties.maxAttempts() - attempts));
    }

    private void enforceResendDelay(String phoneE164, OtpPurpose purpose) {
        String key = cooldownKey(phoneE164, purpose);
        if (Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(key, "1", properties.resendDelay()))) {
            return;
        }
        Long ttl = redis.getExpire(key, TimeUnit.SECONDS);
        long retryAfter = ttl == null || ttl < 1 ? 1 : ttl;
        throw new BusinessException(
                IdentityErrorCode.OTP_RESEND_TOO_EARLY,
                "Nouveau code demandé trop tôt",
                Map.of(ProblemDetails.RETRY_AFTER_SECONDS, retryAfter));
    }

    private void send(String phoneE164, String message, OtpPurpose purpose) {
        try {
            smsSender.send(phoneE164, message);
        } catch (SmsDeliveryException e) {
            // Rien n'est arrivé à l'utilisateur : il peut redemander un code tout de suite.
            redis.delete(List.of(codeKey(phoneE164, purpose), cooldownKey(phoneE164, purpose)));
            log.error("Échec d'envoi du SMS à {}", PhoneMasker.mask(phoneE164), e);
            throw new BusinessException(IdentityErrorCode.SMS_DELIVERY_FAILED, "Envoi du SMS impossible");
        }
    }

    private String hmac(String phoneE164, OtpPurpose purpose, String code) {
        return Hashes.hmacSha256Hex(pepper, purpose.name() + ":" + phoneE164 + ":" + code);
    }

    static String codeKey(String phoneE164, OtpPurpose purpose) {
        return "otp:" + purpose.name().toLowerCase() + ":" + Hashes.sha256Hex(phoneE164);
    }

    static String cooldownKey(String phoneE164, OtpPurpose purpose) {
        return "otp-cooldown:" + purpose.name().toLowerCase() + ":" + Hashes.sha256Hex(phoneE164);
    }

    private static void requireTogoPhone(String phoneE164) {
        if (phoneE164 == null || !User.TOGO_PHONE_E164.matcher(phoneE164).matches()) {
            throw new IllegalArgumentException("Numéro togolais E.164 attendu (+228XXXXXXXX)");
        }
    }
}
