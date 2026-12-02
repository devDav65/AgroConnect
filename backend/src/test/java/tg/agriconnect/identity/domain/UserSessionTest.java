package tg.agriconnect.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class UserSessionTest {

    private static final Instant NOW = Instant.parse("2026-12-02T10:00:00Z");

    @Test
    void openTrimsAndTruncatesClientSuppliedValues() {
        UserSession session = UserSession.open(UUID.randomUUID(), "  ", "a".repeat(600), null, NOW);

        assertThat(session.getDeviceName()).isNull();
        assertThat(session.getUserAgent()).hasSize(Limits.USER_AGENT_MAX);
        assertThat(session.getLastUsedAt()).isEqualTo(NOW);
        assertThat(session.isActive()).isTrue();
    }

    @Test
    void revocationKeepsTheFirstReason() {
        UserSession session = UserSession.open(UUID.randomUUID(), "Tecno Spark", null, null, NOW);

        session.revoke(SessionRevocationReason.TOKEN_REUSE, NOW);
        session.revoke(SessionRevocationReason.LOGOUT, NOW.plusSeconds(5));

        assertThat(session.isActive()).isFalse();
        assertThat(session.getRevokeReason()).isEqualTo(SessionRevocationReason.TOKEN_REUSE);
        assertThat(session.getRevokedAt()).isEqualTo(NOW);
    }

    @Test
    void refreshTokenIsSingleUseAndExpires() {
        RefreshToken token = new RefreshToken(UUID.randomUUID(), "a".repeat(64), NOW.plusSeconds(60));

        assertThat(token.isExpired(NOW)).isFalse();
        assertThat(token.isExpired(NOW.plusSeconds(60))).isTrue();
        token.markUsed(NOW);
        assertThat(token.isUsed()).isTrue();
        assertThatThrownBy(() -> token.markUsed(NOW)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new RefreshToken(UUID.randomUUID(), "not-a-hash", NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
