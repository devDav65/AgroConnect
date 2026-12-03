package tg.agriconnect.identity.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class TotpTest {

    /** Secret SHA-1 de l'annexe B de la RFC 6238. */
    private static final byte[] RFC_SECRET = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);

    /** Annexe B de la RFC 6238 (SHA-1), 6 derniers chiffres des codes à 8 chiffres. */
    @ParameterizedTest
    @CsvSource({
        "59, 287082",
        "1111111109, 081804",
        "1111111111, 050471",
        "1234567890, 005924",
        "2000000000, 279037",
        "20000000000, 353130"
    })
    void matchesRfc6238TestVectors(long epochSeconds, String expected) {
        Instant time = Instant.ofEpochSecond(epochSeconds);

        assertThat(Totp.code(RFC_SECRET, Totp.step(time))).isEqualTo(expected);
        assertThat(Totp.matchingStep(RFC_SECRET, expected, time, step -> true)).hasValue(Totp.step(time));
    }

    @Test
    void acceptsOneStepOfClockDriftButNotTwo() {
        Instant now = Instant.ofEpochSecond(1_234_567_890);
        long step = Totp.step(now);

        assertThat(Totp.matchingStep(RFC_SECRET, Totp.code(RFC_SECRET, step - 1), now, s -> true))
                .hasValue(step - 1);
        assertThat(Totp.matchingStep(RFC_SECRET, Totp.code(RFC_SECRET, step + 1), now, s -> true))
                .hasValue(step + 1);
        assertThat(Totp.matchingStep(RFC_SECRET, Totp.code(RFC_SECRET, step - 2), now, s -> true))
                .isEmpty();
    }

    @Test
    void refusesStepsRejectedByTheReplayGuardAndMalformedCodes() {
        Instant now = Instant.ofEpochSecond(1_234_567_890);
        String code = Totp.code(RFC_SECRET, Totp.step(now));

        assertThat(Totp.matchingStep(RFC_SECRET, code, now, step -> false)).isEmpty();
        assertThat(Totp.matchingStep(RFC_SECRET, "12345", now, step -> true)).isEmpty();
        assertThat(Totp.matchingStep(RFC_SECRET, "abcdef", now, step -> true)).isEmpty();
        assertThat(Totp.matchingStep(RFC_SECRET, null, now, step -> true)).isEqualTo(OptionalLong.empty());
    }

    /** Vecteurs de la section 10 de la RFC 4648 (sans remplissage). */
    @ParameterizedTest
    @CsvSource({"'', ''", "f, MY", "fo, MZXQ", "foo, MZXW6", "foob, MZXW6YQ", "fooba, MZXW6YTB", "foobar, MZXW6YTBOI"})
    void encodesBase32LikeRfc4648(String input, String expected) {
        assertThat(Totp.base32(input.getBytes(StandardCharsets.US_ASCII))).isEqualTo(expected);
    }

    @Test
    void buildsAnOtpauthUri() {
        assertThat(Totp.otpauthUri("AgriConnect", "+228 90 •• •• 56", "foobar".getBytes(StandardCharsets.US_ASCII)))
                .isEqualTo("otpauth://totp/AgriConnect:%2B228%2090%20%E2%80%A2%E2%80%A2%20%E2%80%A2%E2%80%A2%2056"
                        + "?secret=MZXW6YTBOI&issuer=AgriConnect&algorithm=SHA1&digits=6&period=30");
        assertThat(Totp.newSecret()).hasSize(20).isNotEqualTo(Totp.newSecret());
    }
}
