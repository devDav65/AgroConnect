package tg.agriconnect.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class UserSessionTest {

    private static final Instant NOW = Instant.parse("2026-12-02T10:00:00Z");

    @Test
    void openTrimsAndTruncatesClientSuppliedValues() {
        UserSession session = UserSession.open(UUID.randomUUID(), null, "  ", "a".repeat(600), null, NOW);

        assertThat(session.getDeviceName()).isNull();
        assertThat(session.getUserAgent()).hasSize(Limits.USER_AGENT_MAX);
        assertThat(session.getLastUsedAt()).isEqualTo(NOW);
        assertThat(session.isActive()).isTrue();
    }

    @Test
    void revocationKeepsTheFirstReason() {
        UserSession session = UserSession.open(UUID.randomUUID(), null, "Tecno Spark", null, null, NOW);

        session.revoke(SessionRevocationReason.TOKEN_REUSE, NOW);
        session.revoke(SessionRevocationReason.LOGOUT, NOW.plusSeconds(5));

        assertThat(session.isActive()).isFalse();
        assertThat(session.getRevokeReason()).isEqualTo(SessionRevocationReason.TOKEN_REUSE);
        assertThat(session.getRevokedAt()).isEqualTo(NOW);
    }

    @Test
    void sameDeviceRequiresBothIdentifiers() {
        UUID device = UUID.randomUUID();
        UserSession withDevice = UserSession.open(UUID.randomUUID(), device, null, null, null, NOW);
        UserSession withoutDevice = UserSession.open(UUID.randomUUID(), null, null, null, null, NOW);

        assertThat(withDevice.isSameDevice(device)).isTrue();
        assertThat(withDevice.isSameDevice(UUID.randomUUID())).isFalse();
        assertThat(withDevice.isSameDevice(null)).isFalse();
        assertThat(withoutDevice.isSameDevice(null)).isFalse();
    }
}
