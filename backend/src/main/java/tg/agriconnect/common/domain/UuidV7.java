package tg.agriconnect.common.domain;

import java.security.SecureRandom;
import java.time.Clock;
import java.util.UUID;

/**
 * Génère des UUID version 7 (RFC 9562) : 48 bits d'horodatage Unix en millisecondes suivis de 74
 * bits aléatoires. Triés dans le temps, ils limitent la fragmentation des index B-tree.
 */
public final class UuidV7 {

    private static final SecureRandom RANDOM = new SecureRandom();

    private UuidV7() {}

    public static UUID randomUuid() {
        return randomUuid(Clock.systemUTC());
    }

    static UUID randomUuid(Clock clock) {
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        long millis = clock.millis();
        for (int i = 0; i < 6; i++) {
            bytes[i] = (byte) (millis >>> (40 - 8 * i));
        }
        bytes[6] = (byte) ((bytes[6] & 0x0F) | 0x70); // version 7
        bytes[8] = (byte) ((bytes[8] & 0x3F) | 0x80); // variante IETF
        long msb = 0;
        long lsb = 0;
        for (int i = 0; i < 8; i++) {
            msb = (msb << 8) | (bytes[i] & 0xFF);
            lsb = (lsb << 8) | (bytes[i + 8] & 0xFF);
        }
        return new UUID(msb, lsb);
    }
}
