package tg.agriconnect.common.crypto;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Empreintes cryptographiques en hexadécimal minuscule (algorithmes standard du JDK). */
public final class Hashes {

    private static final HexFormat HEX = HexFormat.of();

    private Hashes() {}

    /** SHA-256 : pour des valeurs à forte entropie (refresh token) ou des clés techniques (Redis). */
    public static String sha256Hex(String value) {
        try {
            return HEX.formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException impossible) {
            throw new IllegalStateException("SHA-256 est toujours disponible", impossible);
        }
    }

    /** HMAC-SHA256 avec une clé secrète : pour des valeurs à faible entropie (OTP, ADR 0003). */
    public static String hmacSha256Hex(byte[] key, String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return HEX.formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException impossible) {
            throw new IllegalStateException("HmacSHA256 est toujours disponible", impossible);
        }
    }

    /** Comparaison en temps constant de deux empreintes. */
    public static boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }
}
