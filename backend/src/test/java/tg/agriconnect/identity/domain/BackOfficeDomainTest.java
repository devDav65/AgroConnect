package tg.agriconnect.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Règles de domaine du back-office (lot 3) : statut, rôles, sessions admin, MFA, motifs. */
class BackOfficeDomainTest {

    private static final Instant NOW = Instant.parse("2026-12-03T10:00:00Z");

    private static User producer() {
        return User.selfRegister("+22890123456", "Kossi", Set.of(RoleCode.PRODUCER, RoleCode.BUYER), NOW);
    }

    @Test
    void suspensionAndReactivationFollowTheAccountStatus() {
        User user = producer();
        user.suspend();
        assertThat(user.getAccountStatus()).isEqualTo(AccountStatus.SUSPENDED);
        assertThatThrownBy(user::suspend).isInstanceOf(IllegalStateException.class);

        user.reactivate();
        assertThat(user.isActive()).isTrue();
        assertThatThrownBy(user::reactivate).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void anAccountAlwaysKeepsOneRole() {
        User user = producer();
        user.revokeRole(RoleCode.BUYER);

        assertThat(user.roleCodes()).containsExactly(RoleCode.PRODUCER);
        assertThatThrownBy(() -> user.revokeRole(RoleCode.PRODUCER)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> user.revokeRole(RoleCode.EXPERT)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void internalRoleIsReplacedNotAdded() {
        UUID superAdmin = UUID.randomUUID();
        User admin = User.createInternal("+22890000001", "Afi", RoleCode.SUPPORT, superAdmin, NOW);

        admin.replaceInternalRole(RoleCode.ADMIN, superAdmin, NOW);

        assertThat(admin.roleCodes()).containsExactly(RoleCode.ADMIN);
        assertThatThrownBy(() -> admin.replaceInternalRole(RoleCode.PRODUCER, superAdmin, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> producer().replaceInternalRole(RoleCode.ADMIN, superAdmin, NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void roleKindsArePartitioned() {
        assertThat(RoleCode.EXPERT.isAdminGranted()).isTrue();
        assertThat(RoleCode.PRODUCER.isAdminGranted()).isFalse();
        assertThat(RoleCode.ADMIN.isAdminGranted()).isFalse();
    }

    @Test
    void adminSessionHasAnAbsoluteAndAnIdleLimit() {
        UserSession session = UserSession.openAdmin(UUID.randomUUID(), "Firefox", null, Duration.ofHours(8), NOW);
        Duration idle = Duration.ofMinutes(30);

        assertThat(session.isAdmin()).isTrue();
        assertThat(session.getDeviceId()).isNull();
        assertThat(session.isExpired(NOW.plus(Duration.ofMinutes(30)), idle)).isFalse();
        assertThat(session.isExpired(NOW.plus(Duration.ofMinutes(31)), idle)).isTrue();

        session.touch(null, NOW.plus(Duration.ofHours(7).plusMinutes(50)));
        assertThat(session.isExpired(NOW.plus(Duration.ofHours(7).plusMinutes(55)), idle))
                .isFalse();
        assertThat(session.isExpired(NOW.plus(Duration.ofHours(8)), idle)).isTrue();

        UserSession userSession = UserSession.open(UUID.randomUUID(), null, null, null, null, NOW);
        assertThat(userSession.getSessionType()).isEqualTo(SessionType.USER);
        assertThat(userSession.isExpired(NOW.plus(Duration.ofDays(400)), null)).isFalse();
    }

    @Test
    void temporaryPasswordMustBeChangedOnce() {
        UserCredential credential = UserCredential.temporary(UUID.randomUUID(), "hash", NOW);
        assertThat(credential.isMustChangePassword()).isTrue();

        credential.changePassword("new-hash", NOW);
        assertThat(credential.isMustChangePassword()).isFalse();
    }

    @Test
    void totpStepsCannotBeReplayed() {
        AdminMfa mfa = new AdminMfa(UUID.randomUUID(), new byte[] {1, 2, 3}, 100, NOW);

        assertThat(mfa.acceptsStep(100)).isFalse();
        assertThat(mfa.acceptsStep(101)).isTrue();
        mfa.recordUsedStep(101);
        assertThatThrownBy(() -> mfa.recordUsedStep(101)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void backupCodeIsSingleUse() {
        AdminBackupCode code = new AdminBackupCode(UUID.randomUUID(), "hash");
        code.markUsed(NOW);

        assertThat(code.isUsed()).isTrue();
        assertThatThrownBy(() -> code.markUsed(NOW)).isInstanceOf(IllegalStateException.class);
        assertThat(code.toString()).doesNotContain("hash");
    }

    @Test
    void statusChangeRequiresAReason() {
        UUID userId = UUID.randomUUID();
        assertThatThrownBy(() ->
                        new UserStatusChange(userId, AccountStatus.ACTIVE, AccountStatus.SUSPENDED, "  ok ", null, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new UserStatusChange(
                        userId, AccountStatus.ACTIVE, AccountStatus.SUSPENDED, "x".repeat(501), null, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(new UserStatusChange(userId, AccountStatus.ACTIVE, AccountStatus.SUSPENDED, " Fraude ", null, NOW)
                        .getReason())
                .isEqualTo("Fraude");
    }
}
