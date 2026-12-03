package tg.agriconnect.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import tg.agriconnect.IntegrationTest;
import tg.agriconnect.RecordingSmsSender;
import tg.agriconnect.common.error.BusinessException;
import tg.agriconnect.common.error.CommonErrorCode;
import tg.agriconnect.common.error.ErrorCode;
import tg.agriconnect.common.error.ProblemDetails;
import tg.agriconnect.identity.domain.OtpPurpose;
import tg.agriconnect.identity.domain.RoleCode;
import tg.agriconnect.identity.domain.User;
import tg.agriconnect.identity.infrastructure.UserRepository;

@IntegrationTest
class OtpServiceIntegrationTest {

    @Autowired
    OtpService otpService;

    @Autowired
    RecordingSmsSender sms;

    @Autowired
    StringRedisTemplate redis;

    @Autowired
    UserRepository users;

    private static String randomPhone() {
        return "+228" + ThreadLocalRandom.current().nextInt(10_000_000, 100_000_000);
    }

    /** IP différente à chaque test : la limite par IP ne doit pas interférer entre tests. */
    private static String randomIp() {
        return "198.51.100." + ThreadLocalRandom.current().nextInt(1, 255);
    }

    private String requestCode(String phone, OtpPurpose purpose) {
        otpService.request(phone, purpose, null);
        return sms.lastOtpFor(phone).orElseThrow();
    }

    private static void assertCode(Throwable thrown, ErrorCode expected) {
        assertThat(thrown)
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(expected));
    }

    @Test
    void codeIsSentStoredHashedAndSingleUse() {
        String phone = randomPhone();

        String code = requestCode(phone, OtpPurpose.SIGNUP);

        assertThat(code).matches("\\d{6}");
        String key = OtpService.codeKey(phone, OtpPurpose.SIGNUP);
        assertThat(key).doesNotContain(phone.substring(1));
        assertThat(redis.<String, String>opsForHash().values(key))
                .doesNotContain(code)
                .hasSize(2);
        assertThat(redis.getExpire(key, TimeUnit.SECONDS)).isBetween(1L, 300L);

        assertThatCode(() -> otpService.verify(phone, OtpPurpose.SIGNUP, code)).doesNotThrowAnyException();
        assertCode(
                catchThrowable(() -> otpService.verify(phone, OtpPurpose.SIGNUP, code)), IdentityErrorCode.OTP_EXPIRED);
    }

    @Test
    void wrongCodesReportRemainingAttemptsThenCancelTheCodeAfterFive() {
        String phone = randomPhone();
        String code = requestCode(phone, OtpPurpose.SIGNUP);
        String wrong = code.equals("000000") ? "111111" : "000000";

        for (int remaining = 4; remaining >= 1; remaining--) {
            long expected = remaining;
            assertThatThrownBy(() -> otpService.verify(phone, OtpPurpose.SIGNUP, wrong))
                    .isInstanceOfSatisfying(BusinessException.class, ex -> {
                        assertThat(ex.getErrorCode()).isEqualTo(IdentityErrorCode.OTP_INVALID);
                        assertThat(ex.getProperties()).containsEntry(OtpService.REMAINING_ATTEMPTS, expected);
                    });
        }
        assertCode(
                catchThrowable(() -> otpService.verify(phone, OtpPurpose.SIGNUP, "abc")),
                IdentityErrorCode.OTP_TOO_MANY_ATTEMPTS);
        assertCode(
                catchThrowable(() -> otpService.verify(phone, OtpPurpose.SIGNUP, code)), IdentityErrorCode.OTP_EXPIRED);
    }

    @Test
    void codeIsBoundToItsPurpose() {
        String phone = randomPhone();
        users.saveAndFlush(User.selfRegister(phone, "Yawa", Set.of(RoleCode.SUPPLIER), Instant.now()));

        String resetCode = requestCode(phone, OtpPurpose.PASSWORD_RESET);

        assertCode(
                catchThrowable(() -> otpService.verify(phone, OtpPurpose.SIGNUP, resetCode)),
                IdentityErrorCode.OTP_EXPIRED);
        assertThatCode(() -> otpService.verify(phone, OtpPurpose.PASSWORD_RESET, resetCode))
                .doesNotThrowAnyException();
    }

    @Test
    void newCodeCannotBeRequestedWithinSixtySeconds() {
        String phone = randomPhone();
        otpService.request(phone, OtpPurpose.SIGNUP, null);

        assertThatThrownBy(() -> otpService.request(phone, OtpPurpose.SIGNUP, null))
                .isInstanceOfSatisfying(BusinessException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo(IdentityErrorCode.OTP_RESEND_TOO_EARLY);
                    assertThat((Long) ex.getProperties().get(ProblemDetails.RETRY_AFTER_SECONDS))
                            .isBetween(1L, 60L);
                });
        assertThat(sms.sentTo(phone)).hasSize(1);
    }

    @Test
    void perPhoneLimitAppliesEvenAfterTheResendDelay() {
        String phone = randomPhone();
        for (int i = 0; i < AuthRateLimits.OTP_PER_PHONE.capacity(); i++) {
            otpService.request(phone, OtpPurpose.SIGNUP, randomIp());
            redis.delete(OtpService.cooldownKey(phone, OtpPurpose.SIGNUP)); // simule l'attente de 60 s
        }

        assertCode(
                catchThrowable(() -> otpService.request(phone, OtpPurpose.SIGNUP, randomIp())),
                CommonErrorCode.TOO_MANY_REQUESTS);
    }

    @Test
    void signupForARegisteredNumberSendsNoCode() {
        String phone = randomPhone();
        users.saveAndFlush(User.selfRegister(phone, "Komla", Set.of(RoleCode.BUYER), Instant.now()));

        otpService.request(phone, OtpPurpose.SIGNUP, null);

        assertThat(sms.sentTo(phone))
                .singleElement()
                .satisfies(message ->
                        assertThat(message.message()).contains("deja un compte").doesNotContainPattern("\\d{6}"));
        assertThat(redis.hasKey(OtpService.codeKey(phone, OtpPurpose.SIGNUP))).isFalse();
    }

    @Test
    void passwordResetForAnUnknownNumberSendsNothingAndLooksTheSame() {
        String phone = randomPhone();

        assertThatCode(() -> otpService.request(phone, OtpPurpose.PASSWORD_RESET, null))
                .doesNotThrowAnyException();

        assertThat(sms.sentTo(phone)).isEmpty();
        // Même délai de renvoi que pour un numéro inscrit : rien ne distingue les deux cas.
        assertCode(
                catchThrowable(() -> otpService.request(phone, OtpPurpose.PASSWORD_RESET, null)),
                IdentityErrorCode.OTP_RESEND_TOO_EARLY);
    }

    @Test
    void verifyWithoutAnyRequestIsExpired() {
        assertCode(
                catchThrowable(() -> otpService.verify(randomPhone(), OtpPurpose.SIGNUP, "123456")),
                IdentityErrorCode.OTP_EXPIRED);
    }

    private static Throwable catchThrowable(org.assertj.core.api.ThrowableAssert.ThrowingCallable callable) {
        return org.assertj.core.api.Assertions.catchThrowable(callable);
    }
}
