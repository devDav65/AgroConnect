package tg.agriconnect.identity.application;

import java.net.InetAddress;
import java.time.Duration;
import tg.agriconnect.common.ratelimit.RateLimitPolicy;
import tg.agriconnect.common.ratelimit.RateLimiter;

/**
 * Limites de débit de l'authentification (API4:2023, CLAUDE.md §5). Dépassement → {@code 429
 * TOO_MANY_REQUESTS} avec {@code Retry-After}. Elles sont vérifiées avant tout calcul coûteux
 * (Argon2) et avant de consommer un OTP.
 *
 * <p>Les limites par IP sont larges exprès : les opérateurs mobiles partagent souvent une IP
 * entre de nombreux abonnés (CGNAT). Les limites par numéro protègent un compte précis contre
 * l'essai de mots de passe en série ; contrepartie assumée, un tiers peut bloquer la connexion
 * d'un numéro pendant 15 min au plus. Valeurs à ajuster avec les métriques du pilote (phase 4).
 */
final class AuthRateLimits {

    // OTP (le délai de 60 s entre deux codes est géré à part par OtpService)
    static final RateLimitPolicy OTP_PER_PHONE = new RateLimitPolicy("otp-phone", 5, Duration.ofHours(1));
    static final RateLimitPolicy OTP_PER_IP = new RateLimitPolicy("otp-ip", 30, Duration.ofMinutes(10));

    // Connexion : essais de mots de passe en série
    static final RateLimitPolicy LOGIN_PER_PHONE = new RateLimitPolicy("login-phone", 10, Duration.ofMinutes(15));
    static final RateLimitPolicy LOGIN_PER_IP = new RateLimitPolicy("login-ip", 100, Duration.ofMinutes(10));

    // Inscription (l'OTP limite déjà les essais de code)
    static final RateLimitPolicy REGISTER_PER_IP = new RateLimitPolicy("register-ip", 30, Duration.ofMinutes(10));

    // Rafraîchissement (jeton à 256 bits : limite contre la surcharge, pas contre la devinette)
    static final RateLimitPolicy REFRESH_PER_IP = new RateLimitPolicy("refresh-ip", 300, Duration.ofMinutes(10));

    // Mot de passe oublié
    static final RateLimitPolicy RESET_PER_PHONE =
            new RateLimitPolicy("password-reset-phone", 10, Duration.ofMinutes(15));
    static final RateLimitPolicy RESET_PER_IP = new RateLimitPolicy("password-reset-ip", 30, Duration.ofMinutes(10));

    // Changement de mot de passe : devinette du mot de passe actuel avec un access token volé
    static final RateLimitPolicy CHANGE_PASSWORD_PER_USER =
            new RateLimitPolicy("change-password-user", 10, Duration.ofMinutes(15));

    // Back-office (ADR 0005) : connexion, puis étapes du défi (mot de passe, MFA)
    static final RateLimitPolicy ADMIN_LOGIN_PER_PHONE =
            new RateLimitPolicy("admin-login-phone", 10, Duration.ofMinutes(15));
    static final RateLimitPolicy ADMIN_LOGIN_PER_IP = new RateLimitPolicy("admin-login-ip", 30, Duration.ofMinutes(10));
    static final RateLimitPolicy ADMIN_STEP_PER_IP = new RateLimitPolicy("admin-step-ip", 60, Duration.ofMinutes(10));

    private AuthRateLimits() {}

    /** Limite par IP ; sans IP connue (hors requête HTTP), rien n'est compté. */
    static void consumeForIp(RateLimiter rateLimiter, RateLimitPolicy policy, InetAddress ip) {
        if (ip != null) {
            rateLimiter.consume(policy, ip.getHostAddress());
        }
    }
}
