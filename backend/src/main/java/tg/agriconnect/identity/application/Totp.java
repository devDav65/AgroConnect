package tg.agriconnect.identity.application;

import com.eatthepath.otp.HmacOneTimePasswordGenerator;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Locale;
import java.util.OptionalLong;
import java.util.function.LongPredicate;
import javax.crypto.spec.SecretKeySpec;

/**
 * TOTP RFC 6238 (ADR 0005) : HMAC-SHA1, 6 chiffres, pas de 30 s, tolérance de ±1 pas. Le calcul
 * HOTP est fait par {@code java-otp} avec le pas comme compteur ; ce code ne fait que choisir les
 * pas, comparer en temps constant et encoder le secret.
 */
final class Totp {

    static final int SECRET_BYTES = 20;
    static final long STEP_SECONDS = 30;
    static final int DIGITS = 6;
    private static final int WINDOW = 1;
    private static final char[] BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    private Totp() {}

    static byte[] newSecret() {
        byte[] secret = new byte[SECRET_BYTES];
        RANDOM.nextBytes(secret);
        return secret;
    }

    static long step(Instant now) {
        return Math.floorDiv(now.getEpochSecond(), STEP_SECONDS);
    }

    static String code(byte[] secret, long step) {
        try {
            return new HmacOneTimePasswordGenerator(DIGITS)
                    .generateOneTimePasswordString(new SecretKeySpec(secret, "HmacSHA1"), step, Locale.ROOT);
        } catch (InvalidKeyException e) {
            throw new IllegalStateException("Secret TOTP invalide", e);
        }
    }

    /**
     * Pas correspondant à {@code code} dans la fenêtre de ±1 pas autour de {@code now}, parmi ceux
     * que {@code acceptsStep} autorise (anti-rejeu). Tous les pas sont calculés et comparés en temps
     * constant.
     */
    static OptionalLong matchingStep(byte[] secret, String code, Instant now, LongPredicate acceptsStep) {
        if (code == null || !code.matches("^\\d{6}$")) {
            return OptionalLong.empty();
        }
        byte[] candidate = code.getBytes(StandardCharsets.US_ASCII);
        long current = step(now);
        OptionalLong match = OptionalLong.empty();
        for (long step = current - WINDOW; step <= current + WINDOW; step++) {
            boolean equal = MessageDigest.isEqual(code(secret, step).getBytes(StandardCharsets.US_ASCII), candidate);
            if (equal && acceptsStep.test(step) && match.isEmpty()) {
                match = OptionalLong.of(step);
            }
        }
        return match;
    }

    /** URI {@code otpauth://} lue par les applications d'authentification (QR code). */
    static String otpauthUri(String issuer, String accountName, byte[] secret) {
        String label = encode(issuer) + ":" + encode(accountName);
        return "otpauth://totp/" + label + "?secret=" + base32(secret) + "&issuer=" + encode(issuer)
                + "&algorithm=SHA1&digits=" + DIGITS + "&period=" + STEP_SECONDS;
    }

    /** Base32 RFC 4648 sans remplissage (format des secrets TOTP). */
    static String base32(byte[] data) {
        StringBuilder out = new StringBuilder((data.length * 8 + 4) / 5);
        int buffer = 0;
        int bits = 0;
        for (byte b : data) {
            buffer = (buffer << 8) | (b & 0xFF);
            bits += 8;
            while (bits >= 5) {
                out.append(BASE32[(buffer >> (bits - 5)) & 0x1F]);
                bits -= 5;
            }
        }
        if (bits > 0) {
            out.append(BASE32[(buffer << (5 - bits)) & 0x1F]);
        }
        return out.toString();
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
