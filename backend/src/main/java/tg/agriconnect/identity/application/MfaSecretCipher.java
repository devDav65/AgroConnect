package tg.agriconnect.identity.application;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.UUID;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * Chiffrement des secrets TOTP en AES-256-GCM (JDK, ADR 0005). Format : version de clé (1 octet) ‖
 * nonce aléatoire (12 octets) ‖ texte chiffré + tag (16 octets). L'identifiant de l'utilisateur est
 * lié en données associées : un secret recopié sur un autre compte ne se déchiffre pas.
 */
@Component
class MfaSecretCipher {

    private static final byte KEY_VERSION = 1;
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecretKey key;
    private final SecureRandom random = new SecureRandom();

    MfaSecretCipher(MfaProperties properties) {
        this.key = new SecretKeySpec(properties.encryptionKeyBytes(), "AES");
    }

    byte[] encrypt(byte[] secret, UUID userId) {
        byte[] nonce = new byte[NONCE_BYTES];
        random.nextBytes(nonce);
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, nonce));
            cipher.updateAAD(associatedData(userId));
            byte[] encrypted = cipher.doFinal(secret);
            return ByteBuffer.allocate(1 + NONCE_BYTES + encrypted.length)
                    .put(KEY_VERSION)
                    .put(nonce)
                    .put(encrypted)
                    .array();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Chiffrement du secret MFA impossible", e);
        }
    }

    byte[] decrypt(byte[] ciphertext, UUID userId) {
        if (ciphertext.length < 1 + NONCE_BYTES + TAG_BITS / 8 || ciphertext[0] != KEY_VERSION) {
            throw new IllegalStateException("Secret MFA chiffré invalide");
        }
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(
                    Cipher.DECRYPT_MODE,
                    key,
                    new GCMParameterSpec(TAG_BITS, Arrays.copyOfRange(ciphertext, 1, 1 + NONCE_BYTES)));
            cipher.updateAAD(associatedData(userId));
            return cipher.doFinal(ciphertext, 1 + NONCE_BYTES, ciphertext.length - 1 - NONCE_BYTES);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Déchiffrement du secret MFA impossible", e);
        }
    }

    private static byte[] associatedData(UUID userId) {
        return ("admin-mfa:" + userId).getBytes(StandardCharsets.US_ASCII);
    }
}
