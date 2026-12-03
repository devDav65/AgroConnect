package tg.agriconnect.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RefreshTokenTest {

    private static final Instant NOW = Instant.parse("2026-12-03T10:00:00Z");
    private static final Duration GRACE = Duration.ofSeconds(60);

    private static RefreshToken token(String hashChar) {
        return new RefreshToken(UUID.randomUUID(), hashChar.repeat(64), NOW.plusSeconds(600));
    }

    @Test
    void exchangeIsSingleUseAndChainsTheSuccessor() {
        RefreshToken token = token("a");
        RefreshToken successor = token("b");

        assertThat(token.isUsable(NOW)).isTrue();
        token.exchangeFor(successor, NOW);

        assertThat(token.isUsed()).isTrue();
        assertThat(token.isUsable(NOW)).isFalse();
        assertThat(token.getReplacedById()).isEqualTo(successor.getId());
        assertThatThrownBy(() -> token.exchangeFor(token("c"), NOW)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void gracePeriodIsCountedFromTheRotationInclusive() {
        RefreshToken token = token("a");
        assertThat(token.isWithinGracePeriod(NOW, GRACE)).isFalse();

        token.exchangeFor(token("b"), NOW);

        assertThat(token.isWithinGracePeriod(NOW.plusSeconds(60), GRACE)).isTrue();
        assertThat(token.isWithinGracePeriod(NOW.plusSeconds(60).plusNanos(1_000), GRACE))
                .isFalse();
    }

    @Test
    void rechainKeepsTheRotationTime() {
        RefreshToken token = token("a");
        RefreshToken newSuccessor = token("c");
        assertThatThrownBy(() -> token.rechainTo(newSuccessor)).isInstanceOf(IllegalStateException.class);

        token.exchangeFor(token("b"), NOW);
        token.rechainTo(newSuccessor);

        assertThat(token.getReplacedById()).isEqualTo(newSuccessor.getId());
        assertThat(token.getUsedAt()).isEqualTo(NOW);
    }

    @Test
    void revokedOrExpiredTokenIsNotUsable() {
        RefreshToken revoked = token("a");
        revoked.revoke(NOW);
        revoked.revoke(NOW.plusSeconds(5));

        assertThat(revoked.isUsable(NOW)).isFalse();
        assertThat(revoked.getRevokedAt()).isEqualTo(NOW);
        assertThatThrownBy(() -> revoked.exchangeFor(token("b"), NOW)).isInstanceOf(IllegalStateException.class);
        assertThat(token("a").isUsable(NOW.plusSeconds(600))).isFalse();
    }

    @Test
    void onlySha256HexDigestsAreAccepted() {
        assertThatThrownBy(() -> new RefreshToken(UUID.randomUUID(), "not-a-hash", NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
