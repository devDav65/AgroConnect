package tg.agriconnect.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MfaSecretCipherTest {

    private static MfaProperties properties(byte[] key) {
        return new MfaProperties(Base64.getEncoder().encodeToString(key), "AgriConnect", Duration.ofMinutes(5), 5);
    }

    private final MfaSecretCipher cipher = new MfaSecretCipher(properties(new byte[32]));

    @Test
    void roundTripsWithARandomNonce() {
        UUID user = UUID.randomUUID();
        byte[] secret = Totp.newSecret();

        byte[] first = cipher.encrypt(secret, user);
        byte[] second = cipher.encrypt(secret, user);

        assertThat(first).isNotEqualTo(second).hasSize(1 + 12 + 20 + 16);
        assertThat(first[0]).isEqualTo((byte) 1);
        assertThat(cipher.decrypt(first, user)).isEqualTo(secret);
    }

    @Test
    void ciphertextIsBoundToTheUserAndTamperEvident() {
        UUID user = UUID.randomUUID();
        byte[] encrypted = cipher.encrypt(Totp.newSecret(), user);

        assertThatThrownBy(() -> cipher.decrypt(encrypted, UUID.randomUUID()))
                .isInstanceOf(IllegalStateException.class);
        encrypted[encrypted.length - 1] ^= 1;
        assertThatThrownBy(() -> cipher.decrypt(encrypted, user)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> cipher.decrypt(new byte[] {1, 2}, user)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void anotherKeyCannotDecrypt() {
        UUID user = UUID.randomUUID();
        byte[] otherKey = new byte[32];
        otherKey[0] = 1;
        byte[] encrypted = new MfaSecretCipher(properties(otherKey)).encrypt(Totp.newSecret(), user);

        assertThatThrownBy(() -> cipher.decrypt(encrypted, user)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void keyMustBe32BytesOfBase64() {
        assertThatThrownBy(() -> new MfaSecretCipher(properties(new byte[16])))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 octets");
        assertThatThrownBy(() -> new MfaSecretCipher(
                        new MfaProperties("pas du base64 !", "AgriConnect", Duration.ofMinutes(5), 5)))
                .isInstanceOf(IllegalStateException.class);
    }
}
