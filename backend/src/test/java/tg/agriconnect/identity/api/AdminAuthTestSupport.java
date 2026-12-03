package tg.agriconnect.identity.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.eatthepath.otp.HmacOneTimePasswordGenerator;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tg.agriconnect.identity.domain.AccountStatus;
import tg.agriconnect.identity.domain.RoleCode;
import tg.agriconnect.identity.domain.User;
import tg.agriconnect.identity.domain.UserCredential;
import tg.agriconnect.identity.infrastructure.UserCredentialRepository;
import tg.agriconnect.identity.infrastructure.UserRepository;
import tools.jackson.databind.JsonNode;

/** Comptes internes et parcours de connexion au back-office pour les tests (ADR 0005). */
final class AdminAuthTestSupport {

    static final String BASE = "/api/v1/admin/auth";
    static final String ADMIN_PASSWORD = "karite-de-bassar-2026"; // gitleaks:allow
    static final String NEW_ADMIN_PASSWORD = "anacarde-de-sokode-2027"; // gitleaks:allow

    /** Compte interne créé et sa session ouverte (secret TOTP connu du test). */
    record AdminSession(User user, String phone, String totpSecret, String enrollmentCode, JsonNode tokens) {
        String accessToken() {
            return tokens.get("accessToken").asString();
        }

        String refreshToken() {
            return tokens.get("refreshToken").asString();
        }
    }

    private final AuthApiTestSupport api;
    private final UserRepository users;
    private final UserCredentialRepository credentials;
    private final PasswordEncoder passwordEncoder;

    AdminAuthTestSupport(
            AuthApiTestSupport api,
            UserRepository users,
            UserCredentialRepository credentials,
            PasswordEncoder passwordEncoder) {
        this.api = api;
        this.users = users;
        this.credentials = credentials;
        this.passwordEncoder = passwordEncoder;
    }

    User createInternal(RoleCode role, boolean temporaryPassword) {
        String phone = AuthApiTestSupport.randomPhone();
        User user = users.saveAndFlush(User.createInternal(phone, "Admin " + role, role, null, Instant.now()));
        String hash = passwordEncoder.encode(ADMIN_PASSWORD);
        credentials.saveAndFlush(
                temporaryPassword
                        ? UserCredential.temporary(user.getId(), hash, Instant.now())
                        : new UserCredential(user.getId(), hash, Instant.now()));
        return user;
    }

    MvcTestResult login(String phone, String password) {
        return api.post(BASE + "/login", Map.of("phone", phone, "password", password));
    }

    String challenge(String phone, String expectedStep) {
        MvcTestResult result = login(phone, ADMIN_PASSWORD);
        assertThat(result).hasStatusOk();
        JsonNode body = api.body(result);
        assertThat(body.get("nextStep").asString()).isEqualTo(expectedStep);
        return body.get("challengeToken").asString();
    }

    /** Démarre l'enrôlement ; renvoie le secret Base32. */
    String startEnrollment(String challenge) {
        MvcTestResult result = api.post(BASE + "/mfa/enrollment", Map.of("challengeToken", challenge));
        assertThat(result).hasStatusOk();
        JsonNode body = api.body(result);
        assertThat(body.get("otpauthUri").asString()).startsWith("otpauth://totp/AgriConnect:");
        return body.get("secret").asString();
    }

    /** Crée un compte interne, enrôle sa MFA et ouvre sa session. */
    AdminSession enrolledSession(RoleCode role) {
        User user = createInternal(role, false);
        String challenge = challenge(user.getPhoneE164(), "ENROLL_MFA");
        String secret = startEnrollment(challenge);
        String code = totp(secret, 0);
        MvcTestResult confirmed =
                api.post(BASE + "/mfa/enrollment/confirm", Map.of("challengeToken", challenge, "code", code));
        assertThat(confirmed).hasStatusOk();
        JsonNode body = api.body(confirmed);
        return new AdminSession(user, user.getPhoneE164(), secret, code, body.get("tokens"));
    }

    void suspend(User user) {
        User reloaded = users.findById(user.getId()).orElseThrow();
        if (reloaded.getAccountStatus() == AccountStatus.ACTIVE) {
            reloaded.suspend();
            users.saveAndFlush(reloaded);
        }
    }

    /** Code TOTP du pas courant décalé de {@code stepOffset} (le serveur tolère ±1). */
    static String totp(String base32Secret, int stepOffset) {
        long step = Math.floorDiv(Instant.now().getEpochSecond(), 30) + stepOffset;
        try {
            return new HmacOneTimePasswordGenerator(6)
                    .generateOneTimePasswordString(
                            new SecretKeySpec(base32Decode(base32Secret), "HmacSHA1"), step, Locale.ROOT);
        } catch (java.security.InvalidKeyException e) {
            throw new IllegalStateException(e);
        }
    }

    static String wrongTotp(String base32Secret) {
        String right = totp(base32Secret, 0);
        String wrong;
        do {
            wrong = String.format("%06d", ThreadLocalRandom.current().nextInt(1_000_000));
        } while (wrong.equals(right) || wrong.equals(totp(base32Secret, -1)) || wrong.equals(totp(base32Secret, 1)));
        return wrong;
    }

    private static byte[] base32Decode(String value) {
        String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int buffer = 0;
        int bits = 0;
        for (char c : value.toCharArray()) {
            buffer = (buffer << 5) | alphabet.indexOf(c);
            bits += 5;
            if (bits >= 8) {
                out.write((buffer >> (bits - 8)) & 0xFF);
                bits -= 8;
            }
        }
        return out.toByteArray();
    }
}
