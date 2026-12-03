package tg.agriconnect.common.crypto;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class HashesTest {

    @Test
    void sha256MatchesKnownVector() {
        assertThat(Hashes.sha256Hex("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @Test
    void hmacSha256MatchesRfc4231TestCase2() {
        assertThat(Hashes.hmacSha256Hex("Jefe".getBytes(StandardCharsets.UTF_8), "what do ya want for nothing?"))
                .isEqualTo("5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843");
    }

    @Test
    void constantTimeEquals() {
        assertThat(Hashes.constantTimeEquals("abc", "abc")).isTrue();
        assertThat(Hashes.constantTimeEquals("abc", "abd")).isFalse();
        assertThat(Hashes.constantTimeEquals("abc", "abcd")).isFalse();
    }
}
